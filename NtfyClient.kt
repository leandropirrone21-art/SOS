package de.example.sosalarm

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

/** Sendet Push und E-Mail ueber ntfy (kostenlos, ohne Konto und ohne API-Schluessel). */
object NtfyClient {
    private const val ATTEMPTS = 2
    private const val RETRY_DELAY_MS = 1_500L

    private data class Outcome(val ok: Boolean, val text: String)

    /** Leere Liste, wenn der ntfy-Weg ausgeschaltet ist. */
    suspend fun send(
        prefs: Prefs,
        kind: AlarmKind,
        person: String,
        message: String,
        mapsLink: String?
    ): List<ChannelResult> {
        if (!prefs.ntfyEnabled) return emptyList()
        val server = prefs.ntfyServer
        if (!Ntfy.isValidServer(server)) {
            return listOf(ChannelResult(false, "Push (ntfy): Server muss mit https:// beginnen."))
        }
        val topic = prefs.ntfyTopic
        val title = Ntfy.title(kind, person)
        val results = ArrayList<ChannelResult>()

        val push = publish(server, payload(topic, title, message, kind, mapsLink, null))
        results += ChannelResult(push.ok, "Push (ntfy): ${push.text}")

        val emails = prefs.emailList().take(Ntfy.MAX_EMAIL_RECIPIENTS)
        if (emails.isNotEmpty()) {
            val mailTopic = Ntfy.mailTopic(topic)
            var accepted = 0
            var lastProblem = ""
            for (address in emails) {
                val outcome = publish(server, payload(mailTopic, title, message, kind, mapsLink, address))
                if (outcome.ok) accepted++ else lastProblem = outcome.text
            }
            val text = if (accepted == emails.size) {
                "E-Mail (ntfy): an $accepted Adressen übergeben."
            } else {
                "E-Mail (ntfy): $accepted von ${emails.size} übergeben ($lastProblem)"
            }
            results += ChannelResult(accepted > 0, text)
        }
        return results
    }

    private fun payload(
        topic: String,
        title: String,
        message: String,
        kind: AlarmKind,
        mapsLink: String?,
        email: String?
    ): ByteArray = JSONObject().apply {
        put("topic", topic)
        put("title", title)
        put("message", message)
        put("priority", Ntfy.priority(kind))
        put("tags", JSONArray(Ntfy.tags(kind)))
        // Tippen auf die Benachrichtigung oeffnet direkt die Karte.
        if (mapsLink != null) put("click", mapsLink)
        if (email != null) put("email", email)
    }.toString().toByteArray(Charsets.UTF_8)

    private suspend fun publish(server: String, body: ByteArray): Outcome {
        var problem = "unbekannter Fehler."
        for (attempt in 1..ATTEMPTS) {
            try {
                val code = withContext(Dispatchers.IO) { post(Ntfy.normalizeServer(server) + "/", body) }
                if (code in 200..299) return Outcome(true, "gesendet.")
                problem = if (code == 429) "Tageslimit/Tempolimit des Servers erreicht (HTTP 429)." else "Server antwortet mit HTTP $code."
                // 4xx wird durch Wiederholen nicht besser.
                if (code in 400..499) break
            } catch (e: IOException) {
                problem = "Netzwerkfehler (${e.javaClass.simpleName})."
            }
            if (attempt < ATTEMPTS) delay(RETRY_DELAY_MS)
        }
        return Outcome(false, problem)
    }

    private fun post(url: String, body: ByteArray): Int {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 8_000
            connection.readTimeout = 10_000
            connection.doOutput = true
            connection.setFixedLengthStreamingMode(body.size)
            connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            connection.outputStream.use { it.write(body) }
            val code = connection.responseCode
            (if (code in 200..299) connection.inputStream else connection.errorStream)?.close()
            return code
        } finally {
            connection.disconnect()
        }
    }
}
