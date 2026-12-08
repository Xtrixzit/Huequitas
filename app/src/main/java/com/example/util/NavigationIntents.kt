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
    fun openGoogleMaps(context: Context, latitude: Double, longitude: Double, label: String) {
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
        val encodedLabel = Uri.encode(label)
        val geoUri = Uri.parse("geo:$latitude,$longitude?q=$latitude,$longitude($encodedLabel)")
        val mapIntent = Intent(Intent.ACTION_VIEW, geoUri)
        val chooser = Intent.createChooser(mapIntent, "Abrir en Mapas").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(chooser)
        } catch (_: ActivityNotFoundException) {
            val appleMapsWebUri = Uri.parse("https://maps.apple.com/?ll=$latitude,$longitude&q=$encodedLabel")
            openBrowserFallback(context, appleMapsWebUri)
        }
    }

    fun openWaze(context: Context, latitude: Double, longitude: Double) {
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
        val directPlaceId = if (rawLink != null && rawLink.startsWith("ChIJ") && !rawLink.contains(" ")) {
            rawLink
        } else {
            placeIdMatch
        }

        if (!directPlaceId.isNullOrBlank()) {
            val writeReviewUri = Uri.parse(
                "https://search.google.com/local/writereview?placeid=${Uri.encode(directPlaceId)}"
            )
            openBrowserFallback(context, writeReviewUri)
            return
        }

        if (!rawLink.isNullOrBlank() && (rawLink.startsWith("https://") || rawLink.startsWith("http://"))) {
            val mapsAppIntent = Intent(Intent.ACTION_VIEW, Uri.parse(rawLink)).apply {
                setPackage("com.google.android.apps.maps")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            try {
                context.startActivity(mapsAppIntent)
            } catch (_: ActivityNotFoundException) {
                openBrowserFallback(context, Uri.parse(rawLink))
            }
            return
        }

        val query = Uri.encode("${hueca.name} ${hueca.neighborhood} ${hueca.address}")
        val searchUri = Uri.parse("geo:${hueca.latitude},${hueca.longitude}?q=$query")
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
        val geoUri = if (userLocation != null) {
            Uri.parse("geo:${userLocation.latitude},${userLocation.longitude}?q=$encodedQuery")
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
            val webQuery = if (userLocation != null) {
                "https://www.google.com/maps/search/?api=1&query=$encodedQuery&center=${userLocation.latitude},${userLocation.longitude}"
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
