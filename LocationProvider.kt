package de.example.sosalarm

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Holt den Standort mit hartem Zeitlimit. Ohne Limit kann ein fehlender GPS-Fix (z. B. in
 * Gebaeuden) den gesamten Alarm blockieren, weil die Nachricht erst nach dem Standort gesendet wird.
 */
object LocationProvider {
    private const val FRESH_FIX_TIMEOUT_MS = 8_000L

    @SuppressLint("MissingPermission")
    suspend fun current(context: Context): LocationFix? {
        val app = context.applicationContext
        val fine = granted(app, Manifest.permission.ACCESS_FINE_LOCATION)
        val coarse = granted(app, Manifest.permission.ACCESS_COARSE_LOCATION)
        if (!fine && !coarse) return null

        val client = LocationServices.getFusedLocationProviderClient(app)
        // HIGH_ACCURACY verlangt ACCESS_FINE_LOCATION; mit nur "ungefaehr" (Android 12+) waere es ein Fehler.
        val priority = if (fine) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY

        val cancellation = CancellationTokenSource()
        val fresh: Location? = try {
            withTimeoutOrNull(FRESH_FIX_TIMEOUT_MS) {
                client.getCurrentLocation(priority, cancellation.token).await()
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } finally {
            cancellation.cancel()
        }

        val location: Location? = fresh ?: try {
            client.lastLocation.await()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }

        return location?.let {
            LocationFix(
                latitude = it.latitude,
                longitude = it.longitude,
                accuracyMeters = if (it.hasAccuracy()) it.accuracy else null,
                timeMillis = it.time
            )
        }
    }

    private fun granted(context: Context, permission: String) =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
}
