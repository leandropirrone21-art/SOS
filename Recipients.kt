package de.example.sosalarm

/** Reine Hilfsfunktionen zum Einlesen und Pruefen von Telefonnummern und E-Mail-Adressen. */
object Recipients {
    private val PHONE_NOISE = Regex("[\\s().\\-/]")
    private val PHONE_VALID = Regex("^\\+?[0-9]{5,20}$")
    private val EMAIL_VALID = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    private val PHONE_SEPARATORS = Regex("[,;\\n]")
    private val EMAIL_SEPARATORS = Regex("[,;\\s]+")

    /** Entfernt Leerzeichen, Klammern, Bindestriche und macht aus fuehrendem 00 ein +. */
    fun normalizePhone(raw: String): String {
        val cleaned = raw.trim().replace(PHONE_NOISE, "")
        return if (cleaned.startsWith("00")) "+" + cleaned.removePrefix("00") else cleaned
    }

    fun isValidPhone(normalized: String): Boolean = PHONE_VALID.matches(normalized)

    private fun phoneEntries(raw: String): List<String> =
        raw.split(PHONE_SEPARATORS).map { it.trim() }.filter { it.isNotEmpty() }

    private fun emailEntries(raw: String): List<String> =
        raw.split(EMAIL_SEPARATORS).map { it.trim() }.filter { it.isNotEmpty() }

    /** Alle gueltigen, normalisierten und deduplizierten SMS-Empfaenger. */
    fun phones(raw: String): List<String> =
        phoneEntries(raw).map(::normalizePhone).filter(::isValidPhone).distinct()

    fun invalidPhoneEntries(raw: String): List<String> =
        phoneEntries(raw).filter { !isValidPhone(normalizePhone(it)) }

    fun isValidEmail(address: String): Boolean = EMAIL_VALID.matches(address)

    fun emails(raw: String): List<String> = emailEntries(raw).filter(::isValidEmail).distinct()

    fun invalidEmailEntries(raw: String): List<String> = emailEntries(raw).filter { !isValidEmail(it) }
}
