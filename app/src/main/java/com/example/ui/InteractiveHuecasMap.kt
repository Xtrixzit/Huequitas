package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.util.GeoPoint
import com.example.util.GeoUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

private const val MIN_MAP_ZOOM = 3.0
private const val MAX_MAP_ZOOM = 19.0

enum class MapLayerStyle(val id: String, val label: String) {
    DARK("dark", "Noche"),
    STREETS("streets", "Urbano"),
    SATELLITE("satellite", "Satélite");

    fun next(): MapLayerStyle = when (this) {
        DARK -> STREETS
        STREETS -> SATELLITE
        SATELLITE -> DARK
    }
}

object MapTileLoader {
    private val client = OkHttpClient.Builder()
        .connectTimeout(3, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    fun buildTileUrls(style: MapLayerStyle, z: Int, x: Int, y: Int): List<String> {
        val n = 1 shl z
        val wrappedX = ((x % n) + n) % n
        if (y < 0 || y >= n) return emptyList()
        return when (style) {
            MapLayerStyle.DARK, MapLayerStyle.STREETS -> listOf(
                "https://tile.openstreetmap.org/$z/$wrappedX/$y.png",
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$z/$y/$wrappedX",
                "https://a.tile.openstreetmap.fr/osmfr/$z/$wrappedX/$y.png",
                "https://a.tile.openstreetmap.fr/hot/$z/$wrappedX/$y.png"
            )
            MapLayerStyle.SATELLITE -> listOf(
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$wrappedX",
                "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$z/$y/$wrappedX"
            )
        }
    }

    suspend fun fetchTile(
        context: Context,
        style: MapLayerStyle,
        z: Int,
        x: Int,
        y: Int
    ): ImageBitmap? = withContext(Dispatchers.IO) {
        val n = 1 shl z
        val wrappedX = ((x % n) + n) % n
        if (y < 0 || y >= n) return@withContext null

        val cacheStyleId = if (style == MapLayerStyle.DARK) MapLayerStyle.STREETS.id else style.id
        val cacheDir = File(context.cacheDir, "map_tiles/$cacheStyleId/$z")
        val cacheFile = File(cacheDir, "${wrappedX}_${y}.tile")
        if (cacheFile.exists() && cacheFile.length() > 0L) {
            val cachedBytes = runCatching { cacheFile.readBytes() }.getOrNull()
            val cachedBmp = cachedBytes?.let(::decodeBitmap)
            if (cachedBmp != null) {
                return@withContext cachedBmp
            }
        }

        val urls = buildTileUrls(style, z, wrappedX, y)
        for (url in urls) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Huequitas/1.0 (Android; com.aistudio.huequitas.kxmzpq)")
                    .header("Accept", "image/png,image/jpeg,image/*;q=0.8")
                    .build()
                client.newCall(request).execute().use { response ->
                    if (response.isSuccessful) {
                        val bytes = response.body?.bytes()
                        if (bytes != null && bytes.isNotEmpty()) {
                            val bmp = decodeBitmap(bytes)
                            if (bmp != null) {
                                runCatching {
                                    cacheDir.mkdirs()
                                    cacheFile.writeBytes(bytes)
                                }
                                return@withContext bmp
                            }
                        }
                    }
                }
            } catch (_: Exception) {
                // Try next keyless tile mirror
            }
        }
        null
    }

    private fun decodeBitmap(bytes: ByteArray): ImageBitmap? {
        val opts = BitmapFactory.Options().apply {
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
    }
}

private fun createUberNightTileFilter(): ColorFilter {
    val desaturate = ColorMatrix().apply { setToSaturation(0.22f) }
    val coolInvert = ColorMatrix(
        floatArrayOf(
            -0.91f, 0f, 0f, 0f, 241f,
            0f, -0.89f, 0f, 0f, 243f,
            0f, 0f, -0.83f, 0f, 248f,
            0f, 0f, 0f, 1f, 0f
        )
    )
    coolInvert *= desaturate
    return ColorFilter.colorMatrix(coolInvert)
}

private fun createUberDayTileFilter(): ColorFilter {
    val cleanDay = ColorMatrix().apply { setToSaturation(0.42f) }
    return ColorFilter.colorMatrix(cleanDay)
}

@Composable
fun InteractiveHuecasMap(
    huecas: List<HuecaWithDistance>,
    selectedHuecaId: String?,
    userLocation: GeoPoint?,
    initialCenter: GeoPoint = userLocation ?: GeoUtils.DEFAULT_URBAN_CENTER,
    pickerMode: Boolean = false,
    pickedLocation: GeoPoint? = null,
    bottomOverlayPadding: Dp = 14.dp,
    onSelectHueca: (HuecaWithDistance) -> Unit = {},
    onLocationPicked: (GeoPoint) -> Unit = {},
    onRequestCenterLocation: () -> Unit = {},
    onMapTouchChanged: (Boolean) -> Unit = {},
    onMapBackgroundTap: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val tileRenderFactor = density.density.coerceIn(1.0f, 1.85f).toDouble()

    var centerLat by remember { mutableDoubleStateOf(initialCenter.latitude) }
    var centerLng by remember { mutableDoubleStateOf(initialCenter.longitude) }
    var zoomState by remember { mutableDoubleStateOf(if (pickerMode) 15.0 else 14.0) }
    var cameraAnimJob by remember { mutableStateOf<Job?>(null) }
    var flingJob by remember { mutableStateOf<Job?>(null) }
    var hasAutoCenteredOnGps by remember { mutableStateOf(userLocation != null) }
    var isMapDragging by remember { mutableStateOf(false) }
    val zoom = zoomState.coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)

    var mapStyle by remember { mutableStateOf(MapLayerStyle.DARK) }
    var tileRetryNonce by remember { mutableIntStateOf(0) }
    var isLoadingTiles by remember { mutableStateOf(false) }
    var tileOffline by remember { mutableStateOf(false) }

    val uberNightFilter = remember { createUberNightTileFilter() }
    val uberDayFilter = remember { createUberDayTileFilter() }
    val activeTileFilter = when (mapStyle) {
        MapLayerStyle.DARK -> uberNightFilter
        MapLayerStyle.STREETS -> uberDayFilter
        MapLayerStyle.SATELLITE -> null
    }

    fun animateCameraTo(
        targetLat: Double,
        targetLng: Double,
        targetZoom: Double = zoomState,
        durationMs: Int = 340
    ) {
        flingJob?.cancel()
        cameraAnimJob?.cancel()
        val startLat = centerLat
        val startLng = centerLng
        val startZoom = zoomState
        val endLat = targetLat.coerceIn(-82.0, 82.0)
        val endZoom = targetZoom.coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
        var dLng = targetLng - startLng
        if (dLng > 180.0) dLng -= 360.0
        if (dLng < -180.0) dLng += 360.0

        cameraAnimJob = scope.launch {
            animate(
                initialValue = 0f,
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = FastOutSlowInEasing)
            ) { t, _ ->
                val f = t.toDouble()
                centerLat = startLat + (endLat - startLat) * f
                centerLng = ((startLng + dLng * f + 540.0) % 360.0) - 180.0
                zoomState = startZoom + (endZoom - startZoom) * f
            }
        }
    }

    fun animateZoomTo(targetZoom: Double) {
        val clamped = targetZoom.coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
        flingJob?.cancel()
        cameraAnimJob?.cancel()
        cameraAnimJob = scope.launch {
            animate(
                initialValue = zoomState.toFloat(),
                targetValue = clamped.toFloat(),
                animationSpec = tween(durationMillis = 180, easing = FastOutSlowInEasing)
            ) { value, _ ->
                zoomState = value.toDouble()
            }
        }
    }

    LaunchedEffect(userLocation, pickerMode) {
        if (userLocation != null && !pickerMode && !hasAutoCenteredOnGps) {
            animateCameraTo(userLocation.latitude, userLocation.longitude, zoomState, durationMs = 380)
            hasAutoCenteredOnGps = true
        }
    }

    LaunchedEffect(pickedLocation, pickerMode) {
        if (pickerMode && pickedLocation != null) {
            if (abs(pickedLocation.latitude - centerLat) > 1e-6 ||
                abs(pickedLocation.longitude - centerLng) > 1e-6
            ) {
                centerLat = pickedLocation.latitude
                centerLng = pickedLocation.longitude
            }
        }
    }

    LaunchedEffect(selectedHuecaId, pickerMode) {
        if (!pickerMode && !selectedHuecaId.isNullOrBlank()) {
            val targetHueca = huecas.firstOrNull { it.hueca.id == selectedHuecaId }?.hueca
            if (targetHueca != null) {
                val origin = userLocation
                val spanKm = if (origin != null) {
                    GeoUtils.haversineDistanceKm(
                        origin.latitude,
                        origin.longitude,
                        targetHueca.latitude,
                        targetHueca.longitude
                    )
                } else {
                    0.0
                }
                if (origin != null && spanKm in 0.15..12.0) {
                    // Frame both user beacon and destination pin nicely in the upper map viewport
                    val midLat = (origin.latitude + targetHueca.latitude) / 2.0
                    val midLng = (origin.longitude + targetHueca.longitude) / 2.0
                    val targetZoom = when {
                        spanKm < 0.8 -> 15.2
                        spanKm < 2.2 -> 14.3
                        spanKm < 5.5 -> 13.3
                        else -> 12.2
                    }
                    val latShift = 0.0028 * 2.0.pow(14.0 - targetZoom)
                    animateCameraTo(midLat - latShift, midLng, targetZoom, durationMs = 420)
                } else {
                    val targetZoom = max(zoomState, 15.0)
                    val latShift = 0.0018 * 2.0.pow(14.0 - targetZoom)
                    animateCameraTo(
                        targetHueca.latitude - latShift,
                        targetHueca.longitude,
                        targetZoom,
                        durationMs = 360
                    )
                }
            }
        }
    }

    val tileCache = remember { mutableStateMapOf<String, ImageBitmap>() }
    val pulseTransition = rememberInfiniteTransition(label = "user_pulse")
    val pulseRadius by pulseTransition.animateFloat(
        initialValue = 16f,
        targetValue = 38f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_r"
    )
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.36f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_a"
    )

    // Animated route progress when a destination is selected
    val routeProgress = remember { Animatable(0f) }
    LaunchedEffect(selectedHuecaId) {
        if (selectedHuecaId != null && !pickerMode) {
            routeProgress.snapTo(0f)
            routeProgress.animateTo(1f, animationSpec = tween(480, easing = FastOutSlowInEasing))
        }
    }

    val mapBgColor = when (mapStyle) {
        MapLayerStyle.DARK -> Color(0xFF12151C)
        MapLayerStyle.STREETS -> Color(0xFFECEFF3)
        MapLayerStyle.SATELLITE -> Color(0xFF101820)
    }

    var lastPanVelocityX by remember { mutableDoubleStateOf(0.0) }
    var lastPanVelocityY by remember { mutableDoubleStateOf(0.0) }
    var lastPanMillis by remember { mutableDoubleStateOf(0.0) }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(mapBgColor)
            .testTag("interactive_huecas_map")
            .pointerInput(pickerMode) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val anyPressed = event.changes.any { it.pressed }
                        onMapTouchChanged(anyPressed)
                        if (anyPressed) {
                            flingJob?.cancel()
                        } else if (isMapDragging) {
                            isMapDragging = false
                            val speed = hypot(lastPanVelocityX, lastPanVelocityY)
                            val ageMs = System.currentTimeMillis() - lastPanMillis
                            if (speed > 0.18 && ageMs < 95.0) {
                                val vxStart = lastPanVelocityX.coerceIn(-2.8, 2.8)
                                val vyStart = lastPanVelocityY.coerceIn(-2.8, 2.8)
                                flingJob?.cancel()
                                flingJob = scope.launch {
                                    var vx = vxStart
                                    var vy = vyStart
                                    repeat(18) {
                                        vx *= 0.84
                                        vy *= 0.84
                                        if (hypot(vx, vy) < 0.03) return@launch
                                        val (cx, cy) = GeoUtils.latLngToWorldPx(centerLat, centerLng, zoomState)
                                        val next = GeoUtils.worldPxToLatLng(
                                            cx - (vx * 16.0) / tileRenderFactor,
                                            cy - (vy * 16.0) / tileRenderFactor,
                                            zoomState
                                        )
                                        centerLat = next.latitude.coerceIn(-82.0, 82.0)
                                        centerLng = next.longitude
                                        if (pickerMode) {
                                            onLocationPicked(GeoPoint(centerLat, centerLng))
                                        }
                                        delay(16L)
                                    }
                                }
                            }
                            lastPanVelocityX = 0.0
                            lastPanVelocityY = 0.0
                        }
                    }
                }
            }
            .pointerInput(pickerMode, tileRenderFactor) {
                detectTransformGestures(panZoomLock = false) { centroid, pan, gestureZoom, _ ->
                    cameraAnimJob?.cancel()
                    flingJob?.cancel()
                    isMapDragging = true
                    val currentZoom = zoomState
                    val zoomDelta = if (gestureZoom > 0f && gestureZoom != 1f) {
                        ln(gestureZoom.toDouble()) / ln(2.0)
                    } else {
                        0.0
                    }
                    val newZoom = (currentZoom + zoomDelta).coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
                    val k = 2.0.pow(newZoom - currentZoom)

                    val halfW = size.width / 2.0
                    val halfH = size.height / 2.0
                    val offsetFromCenterX = centroid.x.toDouble() - halfW
                    val offsetFromCenterY = centroid.y.toDouble() - halfH

                    val (cxOld, cyOld) = GeoUtils.latLngToWorldPx(centerLat, centerLng, currentZoom)
                    val worldCentroidX = cxOld + offsetFromCenterX / tileRenderFactor
                    val worldCentroidY = cyOld + offsetFromCenterY / tileRenderFactor

                    val newCx = worldCentroidX * k - (offsetFromCenterX + pan.x.toDouble()) / tileRenderFactor
                    val newCy = worldCentroidY * k - (offsetFromCenterY + pan.y.toDouble()) / tileRenderFactor

                    val nextCenter = GeoUtils.worldPxToLatLng(newCx, newCy, newZoom)
                    zoomState = newZoom
                    centerLat = nextCenter.latitude.coerceIn(-82.0, 82.0)
                    centerLng = nextCenter.longitude

                    val now = System.currentTimeMillis().toDouble()
                    val dt = (now - lastPanMillis).coerceIn(8.0, 64.0)
                    if (abs(zoomDelta) < 0.02) {
                        lastPanVelocityX = lastPanVelocityX * 0.45 + (pan.x / dt) * 0.55
                        lastPanVelocityY = lastPanVelocityY * 0.45 + (pan.y / dt) * 0.55
                    } else {
                        lastPanVelocityX = 0.0
                        lastPanVelocityY = 0.0
                    }
                    lastPanMillis = now

                    if (pickerMode) {
                        onLocationPicked(GeoPoint(centerLat, centerLng))
                    }
                }
            }
            .pointerInput(pickerMode, tileRenderFactor) {
                detectTapGestures(
                    onDoubleTap = { tapOffset ->
                        cameraAnimJob?.cancel()
                        flingJob?.cancel()
                        val currentZoom = zoomState
                        val targetZoom = (floor(currentZoom) + 1.0).coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
                        val k = 2.0.pow(targetZoom - currentZoom)
                        val halfW = size.width / 2.0
                        val halfH = size.height / 2.0
                        val dx = (tapOffset.x.toDouble() - halfW) / tileRenderFactor
                        val dy = (tapOffset.y.toDouble() - halfH) / tileRenderFactor
                        val (cxOld, cyOld) = GeoUtils.latLngToWorldPx(centerLat, centerLng, currentZoom)
                        val newCx = (cxOld + dx) * k - dx
                        val newCy = (cyOld + dy) * k - dy
                        val nextCenter = GeoUtils.worldPxToLatLng(newCx, newCy, targetZoom)
                        centerLat = nextCenter.latitude.coerceIn(-82.0, 82.0)
                        centerLng = nextCenter.longitude
                        if (pickerMode) {
                            onLocationPicked(GeoPoint(centerLat, centerLng))
                        }
                        animateZoomTo(targetZoom)
                    },
                    onTap = { tapOffset ->
                        if (pickerMode) {
                            val currentZoom = zoomState
                            val halfW = size.width / 2.0
                            val halfH = size.height / 2.0
                            val (cx, cy) = GeoUtils.latLngToWorldPx(centerLat, centerLng, currentZoom)
                            val worldX = cx + (tapOffset.x.toDouble() - halfW) / tileRenderFactor
                            val worldY = cy + (tapOffset.y.toDouble() - halfH) / tileRenderFactor
                            val tappedGeo = GeoUtils.worldPxToLatLng(worldX, worldY, currentZoom)
                            onLocationPicked(GeoPoint(tappedGeo.latitude.coerceIn(-82.0, 82.0), tappedGeo.longitude))
                            animateCameraTo(tappedGeo.latitude, tappedGeo.longitude, currentZoom, durationMs = 260)
                        } else {
                            onMapBackgroundTap()
                        }
                    }
                )
            }
            .pointerInput(tileRenderFactor) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Scroll) {
                            val scrollY = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                            if (scrollY != 0f) {
                                cameraAnimJob?.cancel()
                                flingJob?.cancel()
                                zoomState = (zoomState - scrollY * 0.45)
                                    .coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
                            }
                        }
                    }
                }
            }
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        if (widthPx <= 0f || heightPx <= 0f) return@BoxWithConstraints

        val tileZoom = floor(zoom).toInt().coerceIn(MIN_MAP_ZOOM.toInt(), MAX_MAP_ZOOM.toInt())
        val pxScale = 2.0.pow(zoom - tileZoom) * tileRenderFactor

        val (centerWorldX, centerWorldY) = GeoUtils.latLngToWorldPx(centerLat, centerLng, tileZoom.toDouble())
        val topLeftWorldX = centerWorldX - (widthPx / 2.0) / pxScale
        val topLeftWorldY = centerWorldY - (heightPx / 2.0) / pxScale

        val numTilesAxis = 1 shl tileZoom
        val minTileX = floor(topLeftWorldX / GeoUtils.TILE_SIZE).toInt()
        val maxTileX = floor((topLeftWorldX + widthPx / pxScale) / GeoUtils.TILE_SIZE).toInt()
        val minTileY = floor(topLeftWorldY / GeoUtils.TILE_SIZE).toInt().coerceIn(0, numTilesAxis - 1)
        val maxTileY = floor((topLeftWorldY + heightPx / pxScale) / GeoUtils.TILE_SIZE).toInt().coerceIn(0, numTilesAxis - 1)

        val tileCacheBucket = if (mapStyle == MapLayerStyle.DARK) MapLayerStyle.STREETS.id else mapStyle.id

        // Prefetch visible tiles concurrently with disk cache and progressive rendering
        LaunchedEffect(mapStyle, tileZoom, minTileX, maxTileX, minTileY, maxTileY, tileRetryNonce) {
            val allVisibleKeys = buildList {
                for (tx in minTileX..maxTileX) {
                    val wrappedX = ((tx % numTilesAxis) + numTilesAxis) % numTilesAxis
                    for (ty in minTileY..maxTileY) {
                        val key = "$tileCacheBucket/$tileZoom/$wrappedX/$ty"
                        add(Triple(key, wrappedX, ty))
                    }
                }
            }.distinctBy { it.first }
            val missing = allVisibleKeys.filter { !tileCache.containsKey(it.first) }
            if (missing.isEmpty()) {
                isLoadingTiles = false
                tileOffline = false
                return@LaunchedEffect
            }
            isLoadingTiles = true
            val loadedCount = AtomicInteger(0)
            coroutineScope {
                missing.forEach { (key, tx, ty) ->
                    launch {
                        val bmp = MapTileLoader.fetchTile(context, mapStyle, tileZoom, tx, ty)
                        if (bmp != null) {
                            if (tileCache.size > 160) {
                                val firstKey = tileCache.keys.firstOrNull { !it.startsWith("$tileCacheBucket/$tileZoom/") }
                                if (firstKey != null) tileCache.remove(firstKey)
                            }
                            tileCache[key] = bmp
                            loadedCount.incrementAndGet()
                        }
                    }
                }
            }
            isLoadingTiles = false
            val anyVisibleCached = allVisibleKeys.any { tileCache.containsKey(it.first) }
            tileOffline = loadedCount.get() == 0 && !anyVisibleCached
        }

        // Uber-style architectural vector map base + raster tile overlay
        val isDarkMap = mapStyle != MapLayerStyle.STREETS
        val blockPrimary = if (isDarkMap) Color(0xFF171B23) else Color(0xFFE3E7ED)
        val blockSecondary = if (isDarkMap) Color(0xFF1B202A) else Color(0xFFDDE2E9)
        val parkFill = if (isDarkMap) Color(0xFF152724) else Color(0xFFD5ECDD)
        val waterFill = if (isDarkMap) Color(0xFF102233) else Color(0xFFC2DDF2)
        val minorStreetColor = if (isDarkMap) Color(0xFF232936) else Color(0xFFFFFFFF)
        val arterialColor = if (isDarkMap) Color(0xFF2F384A) else Color(0xFFFDFBF6)
        val uberRouteGlow = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.28f)
        val uberRouteStroke = if (isDarkMap) Color(0xFFFFFFFF) else Color(0xFF111318)
        val uberRouteAccent = MaterialTheme.colorScheme.primary
        val userBeaconColor = Color(0xFF276EF1) // Iconic Uber navigation blue

        val activeUserGeo = userLocation ?: GeoUtils.DEFAULT_URBAN_CENTER
        val (userWX, userWY) = GeoUtils.latLngToWorldPx(
            activeUserGeo.latitude,
            activeUserGeo.longitude,
            zoom
        )
        val (cWX, cWY) = GeoUtils.latLngToWorldPx(centerLat, centerLng, zoom)
        val userScreenX = (widthPx / 2.0 + (userWX - cWX) * tileRenderFactor).toFloat()
        val userScreenY = (heightPx / 2.0 + (userWY - cWY) * tileRenderFactor).toFloat()

        val selectedItem = if (!pickerMode && !selectedHuecaId.isNullOrBlank()) {
            huecas.firstOrNull { it.hueca.id == selectedHuecaId }
        } else {
            null
        }
        val selectedScreenPos = selectedItem?.let { item ->
            val (hx, hy) = GeoUtils.latLngToWorldPx(item.hueca.latitude, item.hueca.longitude, zoom)
            Offset(
                (widthPx / 2.0 + (hx - cWX) * tileRenderFactor).toFloat(),
                (heightPx / 2.0 + (hy - cWY) * tileRenderFactor).toFloat()
            )
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = (96f * (2.0.pow(zoom - tileZoom)).toFloat()).coerceAtLeast(36f)
            val originX = (-(topLeftWorldX * pxScale)).toFloat()
            val originY = (-(topLeftWorldY * pxScale)).toFloat()
            val startCol = floor(-originX / step).toInt() - 1
            val endCol = floor((size.width - originX) / step).toInt() + 1
            val startRow = floor(-originY / step).toInt() - 1
            val endRow = floor((size.height - originY) / step).toInt() + 1

            for (c in startCol..endCol) {
                for (r in startRow..endRow) {
                    val left = originX + c * step + 4f
                    val top = originY + r * step + 4f
                    val blockSize = (step - 8f).coerceAtLeast(10f)
                    val hash = ((c * 73856093) xor (r * 19349663)) and 0x7
                    val color = when {
                        hash == 0 -> parkFill
                        hash % 2 == 0 -> blockSecondary
                        else -> blockPrimary
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, top),
                        size = Size(blockSize, blockSize),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
            }

            val riverPath = Path().apply {
                moveTo(-40f, size.height * 0.74f)
                quadraticTo(
                    size.width * 0.48f,
                    size.height * 0.58f,
                    size.width + 40f,
                    size.height * 0.36f
                )
            }
            drawPath(
                path = riverPath,
                color = waterFill.copy(alpha = 0.75f),
                style = Stroke(width = (22f * (2.0.pow(zoom - tileZoom)).toFloat()).coerceIn(14f, 38f))
            )

            for (c in startCol..endCol) {
                val x = originX + c * step
                val isAvenue = ((c % 3) + 3) % 3 == 0
                drawLine(
                    color = if (isAvenue) arterialColor else minorStreetColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = if (isAvenue) 8f else 3.2f
                )
            }
            for (r in startRow..endRow) {
                val y = originY + r * step
                val isAvenue = ((r % 3) + 3) % 3 == 0
                drawLine(
                    color = if (isAvenue) arterialColor else minorStreetColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = if (isAvenue) 8f else 3.2f
                )
            }

            // Real raster map tiles with Uber color grading & seamless parent upscaling
            for (tx in minTileX..maxTileX) {
                val wrappedX = ((tx % numTilesAxis) + numTilesAxis) % numTilesAxis
                for (ty in minTileY..maxTileY) {
                    val leftPx = ((tx * GeoUtils.TILE_SIZE - topLeftWorldX) * pxScale).roundToInt()
                    val topPx = ((ty * GeoUtils.TILE_SIZE - topLeftWorldY) * pxScale).roundToInt()
                    val rightPx = (((tx + 1) * GeoUtils.TILE_SIZE - topLeftWorldX) * pxScale).roundToInt()
                    val bottomPx = (((ty + 1) * GeoUtils.TILE_SIZE - topLeftWorldY) * pxScale).roundToInt()
                    val dstW = (rightPx - leftPx).coerceAtLeast(1)
                    val dstH = (bottomPx - topPx).coerceAtLeast(1)

                    val exactKey = "$tileCacheBucket/$tileZoom/$wrappedX/$ty"
                    val exactBmp = tileCache[exactKey]
                    if (exactBmp != null) {
                        drawImage(
                            image = exactBmp,
                            dstOffset = IntOffset(leftPx, topPx),
                            dstSize = IntSize(dstW, dstH),
                            colorFilter = activeTileFilter
                        )
                    } else {
                        for (depth in 1..4) {
                            val pz = tileZoom - depth
                            if (pz < MIN_MAP_ZOOM.toInt()) break
                            val pDiv = 1 shl depth
                            val px = wrappedX shr depth
                            val py = ty shr depth
                            val parentBmp = tileCache["$tileCacheBucket/$pz/$px/$py"]
                            if (parentBmp != null) {
                                val subX = wrappedX and (pDiv - 1)
                                val subY = ty and (pDiv - 1)
                                val srcTileW = parentBmp.width / pDiv
                                val srcTileH = parentBmp.height / pDiv
                                drawImage(
                                    image = parentBmp,
                                    srcOffset = IntOffset(subX * srcTileW, subY * srcTileH),
                                    srcSize = IntSize(srcTileW.coerceAtLeast(1), srcTileH.coerceAtLeast(1)),
                                    dstOffset = IntOffset(leftPx, topPx),
                                    dstSize = IntSize(dstW, dstH),
                                    colorFilter = activeTileFilter
                                )
                                break
                            }
                        }
                    }
                }
            }

            // Uber-style curved route arc connecting user location to selected hueca
            if (selectedScreenPos != null && !pickerMode) {
                val start = Offset(userScreenX, userScreenY)
                val end = selectedScreenPos
                val distPx = hypot(end.x - start.x, end.y - start.y)
                if (distPx > 24f) {
                    val mid = Offset((start.x + end.x) / 2f, (start.y + end.y) / 2f)
                    val lift = min(distPx * 0.24f, 95f)
                    val control = Offset(mid.x, mid.y - lift)
                    val t = routeProgress.value.coerceIn(0f, 1f)
                    // Quadratic Bezier partial subdivision for smooth reveal
                    val q0 = Offset(
                        start.x + (control.x - start.x) * t,
                        start.y + (control.y - start.y) * t
                    )
                    val q1 = Offset(
                        control.x + (end.x - control.x) * t,
                        control.y + (end.y - control.y) * t
                    )
                    val curEnd = Offset(
                        q0.x + (q1.x - q0.x) * t,
                        q0.y + (q1.y - q0.y) * t
                    )
                    val arcPath = Path().apply {
                        moveTo(start.x, start.y)
                        quadraticTo(q0.x, q0.y, curEnd.x, curEnd.y)
                    }
                    drawPath(
                        path = arcPath,
                        color = uberRouteGlow,
                        style = Stroke(width = 16f, cap = StrokeCap.Round)
                    )
                    drawPath(
                        path = arcPath,
                        color = uberRouteStroke,
                        style = Stroke(width = 6.5f, cap = StrokeCap.Round)
                    )
                    drawPath(
                        path = arcPath,
                        color = uberRouteAccent.copy(alpha = 0.85f),
                        style = Stroke(
                            width = 3.5f,
                            cap = StrokeCap.Round,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(18f, 14f), 0f)
                        )
                    )
                }
            }

            // Uber iconic user GPS beacon (blue halo + crisp white ring + royal blue dot)
            if (userScreenX in -60f..(size.width + 60f) && userScreenY in -60f..(size.height + 60f)) {
                drawCircle(
                    color = userBeaconColor.copy(alpha = pulseAlpha),
                    radius = pulseRadius,
                    center = Offset(userScreenX, userScreenY)
                )
                drawCircle(
                    color = userBeaconColor.copy(alpha = 0.22f),
                    radius = 20f,
                    center = Offset(userScreenX, userScreenY)
                )
                drawCircle(
                    color = Color.White,
                    radius = 12f,
                    center = Offset(userScreenX, userScreenY)
                )
                drawCircle(
                    color = userBeaconColor,
                    radius = 8f,
                    center = Offset(userScreenX, userScreenY)
                )
            }
        }

        // Route midpoint ETA chip (visible when destination selected & arc is on screen)
        if (selectedItem != null && selectedScreenPos != null && !pickerMode) {
            val midX = ((userScreenX + selectedScreenPos.x) / 2f).roundToInt()
            val distPx = hypot(selectedScreenPos.x - userScreenX, selectedScreenPos.y - userScreenY)
            val arcPeakY = ((userScreenY + selectedScreenPos.y) / 2f - min(distPx * 0.14f, 52f)).roundToInt()
            if (distPx > 90f &&
                midX in 60..(widthPx.toInt() - 60) &&
                arcPeakY in 60..(heightPx.toInt() - 160)
            ) {
                val etaText = formatUberEta(selectedItem.distanceKm)
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF111318),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier
                        .offset {
                            val pillW = with(density) { 88.dp.roundToPx() }
                            val pillH = with(density) { 26.dp.roundToPx() }
                            IntOffset(midX - pillW / 2, arcPeakY - pillH / 2)
                        }
                ) {
                    Text(
                        text = etaText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Hueca Pins OR Uber Floating Center Pin
        if (!pickerMode) {
            huecas.forEach { item ->
                val hueca = item.hueca
                val (hx, hy) = GeoUtils.latLngToWorldPx(hueca.latitude, hueca.longitude, zoom)
                val sx = (widthPx / 2.0 + (hx - cWX) * tileRenderFactor).roundToInt()
                val sy = (heightPx / 2.0 + (hy - cWY) * tileRenderFactor).roundToInt()

                if (sx in -140..(widthPx.toInt() + 140) && sy in -140..(heightPx.toInt() + 140)) {
                    val isSelected = hueca.id == selectedHuecaId
                    UberHuecaPin(
                        item = item,
                        isSelected = isSelected,
                        isDarkMap = isDarkMap,
                        onClick = { onSelectHueca(item) },
                        modifier = Modifier
                            .offset {
                                val pinW = with(density) { (if (isSelected) 168.dp else 72.dp).roundToPx() }
                                val pinH = with(density) { (if (isSelected) 54.dp else 40.dp).roundToPx() }
                                IntOffset(sx - pinW / 2, sy - pinH)
                            }
                            .testTag("map_pin_${hueca.id}")
                    )
                }
            }
        } else {
            // Uber Floating Pickup / Location Pin in dead center with lift & drop physics
            val liftDp by animateDpAsState(
                targetValue = if (isMapDragging) 14.dp else 0.dp,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMedium
                ),
                label = "uber_pin_lift"
            )
            val shadowScale by animateFloatAsState(
                targetValue = if (isMapDragging) 1.45f else 1.0f,
                animationSpec = tween(160),
                label = "uber_pin_shadow"
            )
            val centerX = (widthPx / 2f).roundToInt()
            val centerY = (heightPx / 2f).roundToInt()

            // Ground target dot + shadow right at exact picked coordinate
            Box(
                modifier = Modifier
                    .offset {
                        val s = with(density) { 16.dp.roundToPx() }
                        IntOffset(centerX - s / 2, centerY - s / 2)
                    }
                    .size(16.dp)
                    .scale(shadowScale),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .background(Color.Black.copy(alpha = if (isMapDragging) 0.25f else 0.42f))
                )
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                )
            }

            // Floating black Uber pin with tangerine square core + status pill above
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.offset {
                    val colW = with(density) { 156.dp.roundToPx() }
                    val colH = with(density) { 78.dp.roundToPx() }
                    val liftPx = with(density) { liftDp.roundToPx() }
                    IntOffset(centerX - colW / 2, centerY - colH - liftPx)
                }
            ) {
                AnimatedVisibility(
                    visible = true,
                    enter = fadeIn() + scaleIn(),
                    exit = fadeOut() + scaleOut()
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF111318),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        shadowElevation = 6.dp
                    ) {
                        Text(
                            text = if (isMapDragging) "Suelta para fijar" else "Ubicación fijada",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(4.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF111318),
                    border = BorderStroke(2.dp, Color.White),
                    shadowElevation = 10.dp,
                    modifier = Modifier.size(34.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Box(
                            modifier = Modifier
                                .size(11.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(MaterialTheme.colorScheme.primary)
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .width(3.dp)
                        .height(14.dp)
                        .background(Color(0xFF111318))
                )
            }
        }

        // Attribution / offline chip tucked cleanly at bottom start
        if (!pickerMode) {
            Surface(
                onClick = { tileRetryNonce++ },
                shape = CircleShape,
                color = Color(0xFF111318).copy(alpha = 0.88f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 12.dp, bottom = bottomOverlayPadding)
                    .testTag("map_tile_status_chip")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = if (tileOffline) Icons.Filled.Refresh else Icons.Filled.Explore,
                        contentDescription = "Estado del mapa",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = when {
                            tileOffline -> "Modo vectorial • Reintentar"
                            isLoadingTiles -> "Cargando (${mapStyle.label})..."
                            else -> "© OSM • Esri"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }
        }

        // Uber-style Circular Floating Controls tucked above bottom overlay on the right
        val controlSize = if (pickerMode) 42.dp else 48.dp
        val controlBg = if (isDarkMap) Color(0xFF171A21).copy(alpha = 0.96f) else Color.White.copy(alpha = 0.96f)
        val controlFg = if (isDarkMap) Color.White else Color(0xFF111318)
        val controlBorder = if (isDarkMap) Color.White.copy(alpha = 0.16f) else Color(0xFFD6DBE3)

        Column(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(
                    end = 12.dp,
                    bottom = if (pickerMode) 12.dp else bottomOverlayPadding
                ),
            verticalArrangement = Arrangement.spacedBy(if (pickerMode) 6.dp else 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!pickerMode) {
                Surface(
                    shape = CircleShape,
                    color = if (mapStyle == MapLayerStyle.SATELLITE) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        controlBg
                    },
                    border = BorderStroke(1.dp, controlBorder),
                    shadowElevation = 8.dp
                ) {
                    IconButton(
                        onClick = { mapStyle = mapStyle.next() },
                        modifier = Modifier.size(controlSize).testTag("map_style_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Layers,
                            contentDescription = "Cambiar vista de mapa (${mapStyle.label})",
                            tint = if (mapStyle == MapLayerStyle.SATELLITE) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                controlFg
                            }
                        )
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = controlBg,
                border = BorderStroke(1.dp, controlBorder),
                shadowElevation = 8.dp
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    IconButton(
                        onClick = {
                            val next = floor(zoom + 0.01) + 1.0
                            animateZoomTo(next)
                        },
                        enabled = zoom < MAX_MAP_ZOOM - 0.05,
                        modifier = Modifier.size(controlSize).testTag("map_zoom_in")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Acercar mapa", tint = controlFg)
                    }
                    if (!pickerMode) {
                        HorizontalDivider(
                            modifier = Modifier.width(24.dp),
                            color = controlBorder
                        )
                        Text(
                            text = "${zoom.roundToInt()}x",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = controlFg.copy(alpha = 0.78f),
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                        HorizontalDivider(
                            modifier = Modifier.width(24.dp),
                            color = controlBorder
                        )
                    }
                    IconButton(
                        onClick = {
                            val next = ceil(zoom - 0.01) - 1.0
                            animateZoomTo(next)
                        },
                        enabled = zoom > MIN_MAP_ZOOM + 0.05,
                        modifier = Modifier.size(controlSize).testTag("map_zoom_out")
                    ) {
                        Icon(Icons.Filled.Remove, contentDescription = "Alejar mapa", tint = controlFg)
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = controlBg,
                border = BorderStroke(1.dp, controlBorder),
                shadowElevation = 8.dp
            ) {
                IconButton(
                    onClick = {
                        val target = userLocation ?: GeoUtils.DEFAULT_URBAN_CENTER
                        hasAutoCenteredOnGps = true
                        animateCameraTo(target.latitude, target.longitude, 15.0, durationMs = 340)
                        onRequestCenterLocation()
                        if (pickerMode) {
                            onLocationPicked(target)
                        }
                    },
                    modifier = Modifier.size(controlSize).testTag("map_center_gps")
                ) {
                    Icon(
                        imageVector = Icons.Filled.MyLocation,
                        contentDescription = "Centrar en mi ubicación",
                        tint = userBeaconColor
                    )
                }
            }
        }
    }
}

internal fun formatUberEta(distanceKm: Double): String {
    val mins = if (distanceKm < 0.75) {
        (distanceKm * 12.0).roundToInt().coerceAtLeast(1)
    } else {
        (distanceKm * 2.4 + 2.0).roundToInt().coerceAtLeast(3)
    }
    return "$mins min"
}

@Composable
private fun UberHuecaPin(
    item: HuecaWithDistance,
    isSelected: Boolean,
    isDarkMap: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hueca = item.hueca
    val scale by animateFloatAsState(
        targetValue = if (isSelected) 1.04f else 1.0f,
        animationSpec = spring(dampingRatio = Spring.DampingRatioMediumBouncy),
        label = "pin_scale"
    )

    val pillBg = when {
        isSelected && isDarkMap -> Color.White
        isSelected && !isDarkMap -> Color(0xFF111318)
        hueca.promoActive -> MaterialTheme.colorScheme.secondary
        isDarkMap -> Color(0xFF171A21)
        else -> Color.White
    }
    val pillFg = when {
        isSelected && isDarkMap -> Color(0xFF111318)
        isSelected && !isDarkMap -> Color.White
        hueca.promoActive -> MaterialTheme.colorScheme.onSecondary
        isDarkMap -> Color.White
        else -> Color(0xFF111318)
    }
    val borderStrokeColor = when {
        isSelected -> MaterialTheme.colorScheme.primary
        isDarkMap -> Color.White.copy(alpha = 0.25f)
        else -> Color(0xFFD0D5DD)
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .scale(scale)
            .clickable { onClick() }
    ) {
        if (isSelected) {
            // Uber destination floating split card (ETA black/tangerine block + Name)
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = pillBg,
                border = BorderStroke(1.5.dp, borderStrokeColor),
                modifier = Modifier
                    .shadow(12.dp, RoundedCornerShape(12.dp))
                    .clip(RoundedCornerShape(12.dp))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(4.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Text(
                                text = formatUberEta(item.distanceKm),
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = MaterialTheme.colorScheme.onPrimary,
                                maxLines = 1
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = hueca.name,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = pillFg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .width(96.dp)
                            .padding(end = 6.dp)
                    )
                }
            }
            Box(
                modifier = Modifier
                    .width(2.5.dp)
                    .height(8.dp)
                    .background(pillBg)
            )
            // Ground destination square anchor (signature Uber destination box!)
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(pillFg, RoundedCornerShape(3.dp))
                    .padding(3.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(1.5.dp))
            )
        } else {
            // Compact Uber circular/pill badge
            Surface(
                shape = CircleShape,
                color = pillBg,
                border = BorderStroke(1.2.dp, borderStrokeColor),
                modifier = Modifier
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = cuisineIcon(hueca.cuisineType),
                        contentDescription = hueca.name,
                        tint = if (hueca.promoActive) pillFg else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    if (hueca.promoActive && hueca.promoDiscountPercent > 0L) {
                        Text(
                            text = "-${hueca.promoDiscountPercent}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.ExtraBold),
                            color = pillFg
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Star,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(11.dp)
                        )
                        Spacer(modifier = Modifier.width(2.dp))
                        Text(
                            text = String.format(java.util.Locale.US, "%.1f", hueca.averageRating),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = pillFg
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(if (hueca.promoActive) MaterialTheme.colorScheme.secondary else Color.White)
            )
        }
    }
}
