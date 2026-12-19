package de.example.sosalarm

import android.Manifest
import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.telephony.SmsManager
import androidx.core.content.ContextCompat
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull

/** Versendet SMS und wertet die Sendebestaetigung des Funknetzes aus (statt blind "angestossen" zu melden). */
object SmsSender {
    private const val ACTION_SENT = "de.example.sosalarm.SMS_SENT"
    private const val EXTRA_RECIPIENT = "recipient"
    private const val CONFIRM_TIMEOUT_MS = 25_000L

    suspend fun send(context: Context, numbers: List<String>, message: String): ChannelResult {
        if (numbers.isEmpty()) return ChannelResult(false, "SMS: keine gültigen Empfänger eingetragen.")
        val app = context.applicationContext
        if (ContextCompat.checkSelfPermission(app, Manifest.permission.SEND_SMS) != PackageManager.PERMISSION_GRANTED) {
            return ChannelResult(false, "SMS: Berechtigung fehlt.")
        }
        val manager = smsManager(app) ?: return ChannelResult(false, "SMS: SMS-Dienst nicht verfügbar.")
        val parts = manager.divideMessage(message)

        val failed = ConcurrentHashMap.newKeySet<Int>()
        val pendingParts = AtomicInteger(numbers.size * parts.size)
        val allReported = CompletableDeferred<Unit>()

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context, intent: Intent) {
                if (resultCode != Activity.RESULT_OK) failed.add(intent.getIntExtra(EXTRA_RECIPIENT, -1))
                if (pendingParts.decrementAndGet() <= 0) allReported.complete(Unit)
            }
        }
        ContextCompat.registerReceiver(app, receiver, IntentFilter(ACTION_SENT), ContextCompat.RECEIVER_NOT_EXPORTED)
        try {
            numbers.forEachIndexed { index, number ->
                val sentIntents = ArrayList<PendingIntent>()
                for (part in parts.indices) {
                    val intent = Intent(ACTION_SENT).setPackage(app.packageName).putExtra(EXTRA_RECIPIENT, index)
                    sentIntents.add(
                        PendingIntent.getBroadcast(
                            app, index * 100 + part, intent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    )
                }
                try {
                    manager.sendMultipartTextMessage(number, null, parts, sentIntents, null)
                } catch (e: Exception) {
                    // Es kommt keine Rueckmeldung fuer diesen Empfaenger, also selbst verbuchen.
                    failed.add(index)
                    if (pendingParts.addAndGet(-parts.size) <= 0) allReported.complete(Unit)
                }
            }

            val reported = withTimeoutOrNull(CONFIRM_TIMEOUT_MS) { allReported.await() } != null
            val total = numbers.size
            val ok = (total - failed.size).coerceAtLeast(0)
            return when {
                reported && failed.isEmpty() ->
                    ChannelResult(true, "SMS: an $total Empfänger gesendet.")
                reported && ok > 0 ->
                    ChannelResult(true, "SMS: an $ok von $total Empfängern gesendet, ${failed.size} fehlgeschlagen.")
                reported ->
                    ChannelResult(false, "SMS: Versand fehlgeschlagen (Funknetz, Guthaben, Flugmodus prüfen).")
                else ->
                    ChannelResult(false, "SMS: keine Sendebestätigung vom Funknetz.")
            }
        } finally {
            runCatching { app.unregisterReceiver(receiver) }
        }
    }

    // Context.getSystemService(SmsManager::class.java) liefert erst ab Android 12 (API 31) ein Objekt;
    // auf Android 8 bis 11 ist das Ergebnis null und der SMS-Versand wuerde stillschweigend scheitern.
    @Suppress("DEPRECATION")
    private fun smsManager(context: Context): SmsManager? =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(SmsManager::class.java)
        } else {
            SmsManager.getDefault()
        }
}
