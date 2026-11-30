package com.example.finditcampus.util

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.location.LocationManager
import android.os.Build
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import kotlin.coroutines.resume

object LocationUtils {

    fun isLocationEnabled(context: Context): Boolean {
        val locationManager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return false
        return LocationManagerCompat.isLocationEnabled(locationManager)
    }

    fun formatCoordinates(latitude: Double, longitude: Double): String {
        return String.format(Locale.US, "%.5f, %.5f", latitude, longitude)
    }

    fun isValidCoordinates(latitude: Double?, longitude: Double?): Boolean {
        return latitude != null &&
            longitude != null &&
            !latitude.isNaN() &&
            !longitude.isNaN() &&
            latitude in -90.0..90.0 &&
            longitude in -180.0..180.0 &&
            !(latitude == 0.0 && longitude == 0.0)
    }

    suspend fun getAddressFromCoordinates(
        context: Context,
        latitude: Double,
        longitude: Double
    ): String = withContext(Dispatchers.IO) {
        val fallbackLabel = "Pinned Location (${formatCoordinates(latitude, longitude)})"
        if (!Geocoder.isPresent()) {
            return@withContext fallbackLabel
        }

        try {
            val geocoder = Geocoder(context, Locale.getDefault())
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val resolved = withTimeoutOrNull(4000L) {
                    suspendCancellableCoroutine<String?> { continuation ->
                        geocoder.getFromLocation(
                            latitude,
                            longitude,
                            1,
                            object : Geocoder.GeocodeListener {
                                override fun onGeocode(addresses: MutableList<Address>) {
                                    if (continuation.isActive) {
                                        continuation.resume(addresses.firstOrNull()?.let { formatAddress(it) })
                                    }
                                }

                                override fun onError(errorMessage: String?) {
                                    if (continuation.isActive) {
                                        continuation.resume(null)
                                    }
                                }
                            }
                        )
                    }
                }
                resolved ?: fallbackLabel
            } else {
                @Suppress("DEPRECATION")
                val addresses = geocoder.getFromLocation(latitude, longitude, 1)
                if (!addresses.isNullOrEmpty()) {
                    formatAddress(addresses[0])
                } else {
                    fallbackLabel
                }
            }
        } catch (_: Exception) {
            fallbackLabel
        }
    }

    private fun formatAddress(addr: Address): String {
        val parts = mutableListOf<String>()
        val street = addr.thoroughfare ?: if (addr.featureName != null && !addr.featureName.matches(Regex("^\\d+$"))) addr.featureName else null
        val subLocality = addr.subLocality
        val locality = addr.locality

        if (!street.isNullOrBlank()) parts.add(street)
        if (!subLocality.isNullOrBlank()) parts.add(subLocality)
        if (!locality.isNullOrBlank() && locality != subLocality) parts.add(locality)

        return if (parts.isNotEmpty()) {
            parts.joinToString(", ")
        } else {
            addr.getAddressLine(0) ?: "Pinned Location (${formatCoordinates(addr.latitude, addr.longitude)})"
        }
    }
}
