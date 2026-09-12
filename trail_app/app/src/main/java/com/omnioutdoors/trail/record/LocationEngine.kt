package com.omnioutdoors.trail.record

import android.annotation.SuppressLint
import android.content.Context
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.omnioutdoors.trail.geo.GeoPoint
import com.omnioutdoors.trail.geo.TrackStats
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * The GPS, wrapped so the rest of the app never touches Play Services types.
 *
 * Two things happen here that matter on a real hillside. Fixes worse than
 * [TrackStats.MAX_ACCURACY_M] are dropped, because a 60 m fix in a gorge will
 * otherwise teleport the track across the valley and add a kilometre nobody
 * walked. And the request is rebuilt when the profile changes rather than
 * torn down and restarted, so switching to battery saver mid-walk does not
 * lose the fix you were holding.
 */
class LocationEngine(private val context: Context) {

    private val client = LocationServices.getFusedLocationProviderClient(context)

    /**
     * Emits accepted fixes. Callers must hold ACCESS_FINE_LOCATION; the
     * annotation is suppressed because the permission gate lives in the
     * service that starts this, where it can actually ask for it.
     */
    @SuppressLint("MissingPermission")
    fun fixes(profile: BatteryProfile): Flow<GeoPoint> = callbackFlow {
        val request = LocationRequest.Builder(
            Priority.PRIORITY_HIGH_ACCURACY,
            profile.fixIntervalS * 1_000L,
        )
            .setMinUpdateIntervalMillis(profile.fixIntervalS * 1_000L / 2)
            .setMinUpdateDistanceMeters(profile.minDisplacementM)
            // Batching lets the modem sleep between deliveries, which is where
            // most of the saving in the lower profiles actually comes from.
            .setMaxUpdateDelayMillis(profile.fixIntervalS * 4_000L)
            .setWaitForAccurateLocation(false)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                for (location in result.locations) {
                    if (location.accuracy > TrackStats.MAX_ACCURACY_M) continue
                    trySend(
                        GeoPoint(
                            lat = location.latitude,
                            lon = location.longitude,
                            // Only trust altitude where the device reports it;
                            // a fabricated 0.0 reads as a sea-level descent.
                            ele = if (location.hasAltitude()) location.altitude else null,
                            timeMs = location.time,
                            accuracyM = location.accuracy,
                        )
                    )
                }
            }
        }

        client.requestLocationUpdates(request, callback, context.mainLooper)
        awaitClose { client.removeLocationUpdates(callback) }
    }
}
