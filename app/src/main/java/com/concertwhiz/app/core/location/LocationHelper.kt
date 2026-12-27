package com.concertwhiz.app.core.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Geocoder
import android.os.Build
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

data class ResolvedLocation(
    val cityName: String,
    val region: String,
    val latitude: Double,
    val longitude: Double
)

@Singleton
class LocationHelper @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val fusedClient by lazy {
        LocationServices.getFusedLocationProviderClient(context)
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentLocation(): ResolvedLocation? = withContext(Dispatchers.IO) {
        val location = runCatching {
            val tokenSource = CancellationTokenSource()
            fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, tokenSource.token)
                .await()
                ?: fusedClient.lastLocation.await()
        }.getOrNull() ?: return@withContext null

        val reverse = reverseGeocode(location.latitude, location.longitude)
        ResolvedLocation(
            cityName = reverse?.first ?: "Current Area",
            region = reverse?.second ?: "",
            latitude = location.latitude,
            longitude = location.longitude
        )
    }

    suspend fun geocodeCity(query: String): ResolvedLocation? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        val geocoder = Geocoder(context, Locale.getDefault())
        val address = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCoroutine { cont ->
                    geocoder.getFromLocationName(query, 1) { addresses ->
                        cont.resume(addresses.firstOrNull())
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocationName(query, 1)?.firstOrNull()
            }
        }.getOrNull() ?: return@withContext null

        val city = address.locality
            ?: address.subAdminArea
            ?: address.adminArea
            ?: query.substringBefore(",").trim()
        val region = address.adminArea ?: address.countryCode ?: ""

        ResolvedLocation(
            cityName = city,
            region = region,
            latitude = address.latitude,
            longitude = address.longitude
        )
    }

    private suspend fun reverseGeocode(lat: Double, lng: Double): Pair<String, String>? {
        if (!Geocoder.isPresent()) return null
        val geocoder = Geocoder(context, Locale.getDefault())
        val address = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCoroutine { cont ->
                    geocoder.getFromLocation(lat, lng, 1) { addresses ->
                        cont.resume(addresses.firstOrNull())
                    }
                }
            } else {
                @Suppress("DEPRECATION")
                geocoder.getFromLocation(lat, lng, 1)?.firstOrNull()
            }
        }.getOrNull() ?: return null

        val city = address.locality ?: address.subAdminArea ?: address.adminArea ?: "Current Area"
        val region = address.adminArea ?: address.countryCode ?: ""
        return city to region
    }

    companion object {
        fun distanceMiles(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
            val earthRadiusMiles = 3958.8
            val dLat = Math.toRadians(lat2 - lat1)
            val dLon = Math.toRadians(lon2 - lon1)
            val a = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2).pow(2)
            val c = 2 * atan2(sqrt(a), sqrt(1 - a))
            return earthRadiusMiles * c
        }
    }
}
