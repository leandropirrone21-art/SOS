package de.example.sosalarm

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** Ergebnis eines Versandwegs. [delivered] heisst: vom Funknetz bzw. vom ntfy-Server angenommen. */
data class ChannelResult(val delivered: Boolean, val text: String)

data class DispatchResult(val channels: List<ChannelResult>, val locationKnown: Boolean) {
    /** Mindestens ein Weg war erfolgreich. */
    val delivered: Boolean get() = channels.any { it.delivered }

    fun summary(): String {
        val location = if (locationKnown) "Standort wurde mitgesendet." else "Kein Standort verfügbar, Nachricht ohne Standort gesendet."
        return (channels.map { it.text } + location).joinToString("\n")
    }
}

object AlarmDispatcher {
    suspend fun dispatch(context: Context, prefs: Prefs, kind: AlarmKind, update: Boolean): DispatchResult =
        coroutineScope {
            val fix = LocationProvider.current(context)
            val nowMillis = System.currentTimeMillis()
            val timestamp = Messages.formatTimestamp(nowMillis)
            val location = Messages.locationText(fix, nowMillis)
            val person = prefs.name.ifBlank { "Name nicht hinterlegt" }
            val message = Messages.build(kind, person, timestamp, location, update)

            // SMS und ntfy laufen parallel; ein langsamer Weg verzoegert den anderen nicht.
            val sms = async { guarded("SMS") { listOf(SmsSender.send(context, prefs.recipients(), message)) } }
            val ntfy = async {
                guarded("Push (ntfy)") { NtfyClient.send(prefs, kind, person, message, Messages.mapsLink(fix)) }
            }
            DispatchResult(sms.await() + ntfy.await(), locationKnown = fix != null)
        }

    private suspend fun guarded(label: String, block: suspend () -> List<ChannelResult>): List<ChannelResult> =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            listOf(ChannelResult(false, "$label: Fehler (${e.javaClass.simpleName})."))
        }
}
