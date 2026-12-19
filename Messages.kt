package de.example.sosalarm

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class AlarmKind { SOS, CANCEL }

/** Plattformunabhaengige Standortangabe (leichter zu testen als android.location.Location). */
data class LocationFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Float?,
    val timeMillis: Long
)

/**
 * Baut die Nachrichtentexte. Bewusst nur Zeichen aus dem GSM-7-Alphabet (kein "–", keine Emojis):
 * Ein einziges Sonderzeichen schaltet die SMS auf UCS-2 um und halbiert die Zeichen pro Segment.
 */
object Messages {
    const val STALE_AFTER_MS = 2 * 60 * 1000L
    const val NO_LOCATION = "nicht verfügbar (GPS/Standortdienste nicht verfügbar)"

    fun formatTimestamp(millis: Long): String =
        SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.GERMANY).format(Date(millis))

    /** Kartenlink mit Punkt als Dezimaltrenner und 6 Nachkommastellen, unabhaengig von der Geraetesprache. */
    fun mapsLink(fix: LocationFix?): String? =
        fix?.let { String.format(Locale.US, "https://maps.google.com/?q=%.6f,%.6f", it.latitude, it.longitude) }

    fun locationText(fix: LocationFix?, nowMillis: Long): String {
        if (fix == null) return NO_LOCATION
        val link = requireNotNull(mapsLink(fix))
        val details = buildList {
            if (nowMillis - fix.timeMillis > STALE_AFTER_MS) {
                add("Stand " + SimpleDateFormat("HH:mm", Locale.GERMANY).format(Date(fix.timeMillis)))
            }
            fix.accuracyMeters?.let { add("ca. ${it.roundToInt()} m genau") }
        }
        return if (details.isEmpty()) link else "$link (${details.joinToString(", ")})"
    }

    fun build(
        kind: AlarmKind,
        person: String,
        timestamp: String,
        location: String,
        update: Boolean = false
    ): String = when (kind) {
        AlarmKind.SOS -> {
            val head = if (update) "SOS-NOTFALL (AKTUALISIERUNG)" else "SOS-NOTFALL"
            "$head\nVon: $person\nZeit: $timestamp\nStandort: $location\n" +
                "Bitte Hilfe organisieren und ggf. 112 verständigen."
        }
        AlarmKind.CANCEL ->
            "ENTWARNUNG / FEHLALARM\nVon: $person\nZeit: $timestamp\n" +
                "Status: Gefahr besteht nicht mehr.\nLetzter Standort: $location"
    }
}
