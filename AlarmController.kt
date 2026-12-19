package de.example.sosalarm

import android.content.Context
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class Phase { IDLE, SENDING, ACTIVE }

data class AlarmUiState(
    val phase: Phase = Phase.IDLE,
    val status: String = "Bereit",
    val isError: Boolean = false
)

/**
 * Haelt den Alarmzustand prozessweit. Der Versand laeuft in einem eigenen Scope und nicht in der
 * Compose-Composition: Eine Drehung des Geraets oder ein Activity-Neustart bricht den Alarm so nicht mehr ab.
 */
object AlarmController {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _state = MutableStateFlow(AlarmUiState())
    val state: StateFlow<AlarmUiState> = _state.asStateFlow()
    private val running = AtomicBoolean(false)

    @Volatile
    private var restored = false

    /** Stellt nach einem Prozessende den Zustand "Alarm aktiv" wieder her. */
    fun restore(context: Context) {
        if (restored) return
        restored = true
        if (Prefs(context).active) {
            _state.value = AlarmUiState(
                Phase.ACTIVE,
                "Alarm ist noch aktiv. Entwarnung senden, sobald die Gefahr vorbei ist."
            )
        }
    }

    fun hint(text: String) {
        _state.update { if (it.phase == Phase.IDLE) it.copy(status = text, isError = false) else it }
    }

    /** Loest den Alarm aus; ist er schon aktiv, wird er mit frischem Standort erneut gesendet. */
    fun trigger(context: Context) = start(context, AlarmKind.SOS)

    fun cancel(context: Context) = start(context, AlarmKind.CANCEL)

    /** Notausgang, falls keine Entwarnung gesendet werden kann (z. B. kein Netz). */
    fun endLocally(context: Context) {
        if (running.get()) return
        Prefs(context).active = false
        _state.value = AlarmUiState(Phase.IDLE, "Alarm lokal beendet. Es wurde keine Entwarnung gesendet.")
    }

    private fun start(context: Context, kind: AlarmKind) {
        val app = context.applicationContext
        if (!running.compareAndSet(false, true)) return
        val wasActive = _state.value.phase == Phase.ACTIVE
        if (kind == AlarmKind.CANCEL && !wasActive) {
            running.set(false)
            return
        }
        val prefs = Prefs(app)
        if (kind == AlarmKind.SOS) prefs.active = true
        _state.value = AlarmUiState(
            Phase.SENDING,
            when {
                kind == AlarmKind.CANCEL -> "Entwarnung wird versendet …"
                wasActive -> "Aktualisierter Alarm wird versendet …"
                else -> "Alarm wird versendet …"
            }
        )
        scope.launch {
            try {
                val result = try {
                    AlarmDispatcher.dispatch(app, prefs, kind, update = kind == AlarmKind.SOS && wasActive)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    DispatchResult(listOf(ChannelResult(false, "Unerwarteter Fehler (${e.javaClass.simpleName}).")), false)
                }
                _state.value = outcome(prefs, kind, wasActive, result)
            } finally {
                running.set(false)
            }
        }
    }

    private fun outcome(prefs: Prefs, kind: AlarmKind, wasActive: Boolean, result: DispatchResult): AlarmUiState {
        val ok = result.delivered
        return when (kind) {
            AlarmKind.SOS -> {
                // Ohne erfolgreichen Versand bleibt der SOS-Knopf bedienbar (kein "gesperrter" Alarm).
                val active = ok || wasActive
                prefs.active = active
                AlarmUiState(
                    if (active) Phase.ACTIVE else Phase.IDLE,
                    (if (ok) "Alarm versendet.\n" else "ALARM NICHT VERSENDET!\n") + result.summary(),
                    isError = !ok
                )
            }
            AlarmKind.CANCEL ->
                if (ok) {
                    prefs.active = false
                    AlarmUiState(Phase.IDLE, "Entwarnung versendet.\n" + result.summary())
                } else {
                    AlarmUiState(Phase.ACTIVE, "ENTWARNUNG NICHT VERSENDET!\n" + result.summary(), isError = true)
                }
        }
    }
}
