package de.example.sosalarm

import android.content.Context

class Prefs(context: Context) {
    private val p = context.applicationContext.getSharedPreferences("sos_settings", Context.MODE_PRIVATE)

    var name: String
        get() = p.getString("name", "") ?: ""
        set(value) = p.edit().putString("name", value).apply()

    var phoneNumbers: String
        get() = p.getString("phones", "") ?: ""
        set(value) = p.edit().putString("phones", value).apply()

    var emailRecipients: String
        get() = p.getString("emails", "") ?: ""
        set(value) = p.edit().putString("emails", value).apply()

    var holdSeconds: Int
        get() = p.getInt("hold_seconds", 3).coerceIn(MIN_HOLD_SECONDS, MAX_HOLD_SECONDS)
        set(value) = p.edit().putInt("hold_seconds", value.coerceIn(MIN_HOLD_SECONDS, MAX_HOLD_SECONDS)).apply()

    /** Push und E-Mail ueber ntfy.sh: standardmaessig aus (Standort verlaesst sonst nicht das SMS-Netz). */
    var ntfyEnabled: Boolean
        get() = p.getBoolean("ntfy_enabled", false)
        set(value) = p.edit().putBoolean("ntfy_enabled", value).apply()

    var ntfyServer: String
        get() = p.getString("ntfy_server", Ntfy.DEFAULT_SERVER) ?: Ntfy.DEFAULT_SERVER
        set(value) = p.edit().putString("ntfy_server", value.trim().ifBlank { Ntfy.DEFAULT_SERVER }).apply()

    /** Zufaelliges, geheimes Thema; wird beim ersten Zugriff erzeugt und gespeichert. */
    val ntfyTopic: String
        get() {
            val saved = p.getString("ntfy_topic", "") ?: ""
            if (Ntfy.isValidTopic(saved)) return saved
            return regenerateNtfyTopic()
        }

    fun regenerateNtfyTopic(): String {
        val fresh = Ntfy.generateTopic()
        p.edit().putString("ntfy_topic", fresh).apply()
        return fresh
    }

    var cameraKeyEnabled: Boolean
        get() = p.getBoolean("camera_key_enabled", false)
        set(value) = p.edit().putBoolean("camera_key_enabled", value).apply()

    var active: Boolean
        get() = p.getBoolean("active", false)
        set(value) = p.edit().putBoolean("active", value).apply()

    /** Gueltige, normalisierte SMS-Empfaenger (z. B. "+491701234567"). */
    fun recipients(): List<String> = Recipients.phones(phoneNumbers)

    /** Gueltige E-Mail-Empfaenger (Versand ueber ntfy). */
    fun emailList(): List<String> = Recipients.emails(emailRecipients)

    companion object {
        const val MIN_HOLD_SECONDS = 2
        const val MAX_HOLD_SECONDS = 8
    }
}
