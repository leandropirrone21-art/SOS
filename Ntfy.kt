package de.example.sosalarm

import java.security.SecureRandom
import java.util.Random

/**
 * Reine Hilfsfunktionen fuer den kostenlosen Push-/E-Mail-Weg ueber ntfy.sh.
 * ntfy braucht weder Konto noch API-Schluessel: Das Thema (Topic) ist das einzige Geheimnis.
 */
object Ntfy {
    const val DEFAULT_SERVER = "https://ntfy.sh"
    /** Der oeffentliche Server begrenzt E-Mails pro Tag; deshalb nur wenige Adressen. */
    const val MAX_EMAIL_RECIPIENTS = 3

    private const val ALPHABET = "abcdefghijklmnopqrstuvwxyz0123456789"
    private val TOPIC_VALID = Regex("^[A-Za-z0-9_-]{1,64}$")

    /** 24 Zufallszeichen (ca. 124 Bit): nicht erratbar, deshalb ersetzt das Thema ein Passwort. */
    fun generateTopic(random: Random = SecureRandom()): String {
        val sb = StringBuilder("sos-")
        repeat(24) { sb.append(ALPHABET[random.nextInt(ALPHABET.length)]) }
        return sb.toString()
    }

    fun isValidTopic(topic: String): Boolean = TOPIC_VALID.matches(topic)

    fun isValidServer(server: String): Boolean {
        val s = server.trim()
        return s.length > "https://".length && s.startsWith("https://", ignoreCase = true)
    }

    fun normalizeServer(server: String): String = server.trim().trimEnd('/').ifBlank { DEFAULT_SERVER }

    fun subscribeUrl(server: String, topic: String): String = normalizeServer(server) + "/" + topic

    /** E-Mails laufen ueber ein eigenes, nie abonniertes Thema, damit Empfaenger keine doppelte Push-Meldung bekommen. */
    fun mailTopic(topic: String): String = "$topic-mail"

    fun priority(kind: AlarmKind): Int = if (kind == AlarmKind.SOS) 5 else 3

    fun tags(kind: AlarmKind): List<String> =
        if (kind == AlarmKind.SOS) listOf("rotating_light", "sos") else listOf("white_check_mark")

    fun title(kind: AlarmKind, person: String): String =
        (if (kind == AlarmKind.SOS) "SOS-NOTFALL" else "ENTWARNUNG") + ": " + person
}
