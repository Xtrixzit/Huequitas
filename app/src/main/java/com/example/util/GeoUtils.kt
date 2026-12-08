package com.example.util

import kotlin.math.PI
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt
import kotlin.math.tan

data class GeoPoint(val latitude: Double, val longitude: Double)

object GeoUtils {
    private const val EARTH_RADIUS_KM = 6371.0
    const val TILE_SIZE = 256.0

    // Default urban center (Quito historic/La Floresta food district) when GPS is not yet acquired
    val DEFAULT_URBAN_CENTER = GeoPoint(-0.2050, -78.4850)

    fun haversineDistanceKm(
        lat1: Double,
        lon1: Double,
        lat2: Double,
        lon2: Double
    ): Double {
        val dLat = Math.toRadians(lat2 - lat1)
        val dLon = Math.toRadians(lon2 - lon1)
        val rLat1 = Math.toRadians(lat1)
        val rLat2 = Math.toRadians(lat2)
        val a = sin(dLat / 2).pow(2) + cos(rLat1) * cos(rLat2) * sin(dLon / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_KM * c
    }

    fun formatDistance(distanceKm: Double): String {
        return if (distanceKm < 1.0) {
            val meters = (distanceKm * 1000).toInt().coerceAtLeast(10)
            "$meters m"
        } else {
            String.format(java.util.Locale.US, "%.1f km", distanceKm)
        }
    }

    fun latLngToWorldPx(lat: Double, lng: Double, zoom: Double): Pair<Double, Double> {
        val scale = TILE_SIZE * 2.0.pow(zoom)
        val x = ((lng + 180.0) / 360.0) * scale
        val latRad = Math.toRadians(lat.coerceIn(-85.0511, 85.0511))
        val sinLat = sin(latRad)
        val y = (0.5 - ln((1 + sinLat) / (1 - sinLat)) / (4 * PI)) * scale
        return x to y
    }

    fun worldPxToLatLng(worldX: Double, worldY: Double, zoom: Double): GeoPoint {
        val scale = TILE_SIZE * 2.0.pow(zoom)
        val lng = (worldX / scale) * 360.0 - 180.0
        val n = PI - (2.0 * PI * worldY) / scale
        val lat = Math.toDegrees(atan(sinh(n)))
        return GeoPoint(
            latitude = lat.coerceIn(-85.0, 85.0),
            longitude = ((lng + 540.0) % 360.0) - 180.0
        )
    }
}
