package com.example.util

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.example.data.Hueca

object NavigationIntents {
    private val ALLOWED_GOOGLE_MAPS_HOSTS = setOf(
        "maps.google.com",
        "www.google.com",
        "google.com",
        "maps.app.goo.gl",
        "goo.gl"
    )
    private val PLACE_ID_REGEX = Regex("^[A-Za-z0-9_\\-]{6,120}$")

    fun isValidGoogleMapsLinkOrPlaceId(rawInput: String?): Boolean {
        val raw = rawInput?.trim().orEmpty()
        if (raw.isEmpty()) return true
        if (raw.startsWith("ChIJ") && PLACE_ID_REGEX.matches(raw)) return true
        val parsed = runCatching { Uri.parse(raw) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase() ?: return false
        if (scheme != "https") return false
        val host = parsed.host?.lowercase() ?: return false
        if (host !in ALLOWED_GOOGLE_MAPS_HOSTS) return false
        if ((host == "www.google.com" || host == "google.com")) {
            val path = parsed.path.orEmpty()
            if (!path.startsWith("/maps")) return false
        }
        if (host == "goo.gl") {
            val path = parsed.path.orEmpty()
            if (!path.startsWith("/maps")) return false
        }
        return true
    }

    private fun isValidCoordinatePair(lat: Double, lng: Double): Boolean =
        lat.isFinite() && lng.isFinite() && lat in -90.0..90.0 && lng in -180.0..180.0

    fun openGoogleMaps(context: Context, latitude: Double, longitude: Double, label: String) {
        if (!isValidCoordinatePair(latitude, longitude)) return
        val encodedLabel = Uri.encode(label)
        val geoUri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude($encodedLabel)")
        val mapsIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(mapsIntent)
        } catch (_: ActivityNotFoundException) {
            val webUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=$latitude,$longitude")
            openBrowserFallback(context, webUri)
        }
    }

    fun openMapsChooser(context: Context, latitude: Double, longitude: Double, label: String) {
        if (!isValidCoordinatePair(latitude, longitude)) return
        val encodedLabel = Uri.encode(label)
        val geoUri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude($encodedLabel)")
        val mapIntent = Intent(Intent.ACTION_VIEW, geoUri)
        val chooser = Intent.createChooser(mapIntent, "Abrir en Mapas").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            val webFallbackUri = Uri.parse("https://www.google.com/maps/search/?api=1&query=$latitude,$longitude")
            openBrowserFallback(context, webFallbackUri)
        }
    }

    fun openWaze(context: Context, latitude: Double, longitude: Double) {
        if (!isValidCoordinatePair(latitude, longitude)) return
        val wazeAppUri = Uri.parse("waze://?ll=$latitude,$longitude&navigate=yes")
        val wazeIntent = Intent(Intent.ACTION_VIEW, wazeAppUri).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(wazeIntent)
        } catch (_: ActivityNotFoundException) {
            val wazeWebUri = Uri.parse("https://waze.com/ul?ll=$latitude,$longitude&navigate=yes")
            openBrowserFallback(context, wazeWebUri)
        }
    }

    fun shareReviewToGoogleMaps(
        context: Context,
        hueca: Hueca,
        reviewComment: String,
        rating: Int
    ) {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        clipboard?.setPrimaryClip(
            ClipData.newPlainText("Reseña de ${hueca.name}", reviewComment)
        )
        Toast.makeText(
            context,
            "Reseña ($rating★) copiada. Pégala en Google Maps para publicarla.",
            Toast.LENGTH_LONG
        ).show()

        val rawLink = hueca.googleMapsLink?.trim()
        val placeIdMatch = rawLink?.let {
            Regex("(?:place_id:|placeid=)([A-Za-z0-9_\\-]+)").find(it)?.groupValues?.getOrNull(1)
        }
        val directPlaceId = when {
            rawLink != null && rawLink.startsWith("ChIJ") && PLACE_ID_REGEX.matches(rawLink) -> rawLink
            placeIdMatch != null && PLACE_ID_REGEX.matches(placeIdMatch) -> placeIdMatch
            else -> null
        }

        if (!directPlaceId.isNullOrBlank()) {
            val writeReviewUri = Uri.parse(
                "https://search.google.com/local/writereview?placeid=${Uri.encode(directPlaceId)}"
            )
            openBrowserFallback(context, writeReviewUri)
            return
        }

        if (!rawLink.isNullOrBlank() && isValidGoogleMapsLinkOrPlaceId(rawLink) && rawLink.startsWith("https://")) {
            val validatedUri = Uri.parse(rawLink)
            val mapsAppIntent = Intent(Intent.ACTION_VIEW, validatedUri).apply {
                setPackage("com.google.android.apps.maps")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(mapsAppIntent)
            } catch (_: ActivityNotFoundException) {
                openBrowserFallback(context, validatedUri)
            }
            return
        }

        val query = Uri.encode("${hueca.name} ${hueca.neighborhood} ${hueca.address}")
        val searchUri = if (isValidCoordinatePair(hueca.latitude, hueca.longitude)) {
            Uri.parse("geo:${hueca.latitude},${hueca.longitude}?q=$query")
        } else {
            Uri.parse("geo:0,0?q=$query")
        }
        val mapsIntent = Intent(Intent.ACTION_VIEW, searchUri).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(mapsIntent)
        } catch (_: ActivityNotFoundException) {
            val webSearch = Uri.parse(
                "https://www.google.com/maps/search/?api=1&query=$query"
            )
            openBrowserFallback(context, webSearch)
        }
    }

    fun openNearbyStoreInMaps(
        context: Context,
        storeQuery: String,
        userLocation: GeoPoint?
    ) {
        val cleanQuery = storeQuery.trim().ifBlank { "Restaurantes" }
        val encodedQuery = Uri.encode(cleanQuery)
        val validUserLoc = userLocation?.takeIf { isValidCoordinatePair(it.latitude, it.longitude) }
        val geoUri = if (validUserLoc != null) {
            Uri.parse("geo:${validUserLoc.latitude},${validUserLoc.longitude}?q=$encodedQuery")
        } else {
            Uri.parse("geo:0,0?q=$encodedQuery")
        }
        val mapsIntent = Intent(Intent.ACTION_VIEW, geoUri).apply {
            setPackage("com.google.android.apps.maps")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(mapsIntent)
        } catch (_: ActivityNotFoundException) {
            val webQuery = if (validUserLoc != null) {
                "https://www.google.com/maps/search/?api=1&query=$encodedQuery&center=${validUserLoc.latitude},${validUserLoc.longitude}"
            } else {
                "https://www.google.com/maps/search/?api=1&query=$encodedQuery"
            }
            openBrowserFallback(context, Uri.parse(webQuery))
        }
    }

    private fun openBrowserFallback(context: Context, uri: Uri) {
        try {
            val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "No se encontró una aplicación de mapas instalada",
                Toast.LENGTH_SHORT
            ).show()
        }
    }
}
