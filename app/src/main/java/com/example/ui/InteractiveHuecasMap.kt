package com.example.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.material.icons.filled.Place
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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.util.GeoPoint
import com.example.util.GeoUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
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
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

private const val MIN_MAP_ZOOM = 3.0
private const val MAX_MAP_ZOOM = 19.0

enum class MapLayerStyle(val id: String, val label: String) {
    STREETS("streets", "Calles"),
    SATELLITE("satellite", "Satélite")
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
            MapLayerStyle.STREETS -> listOf(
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

        val cacheDir = File(context.cacheDir, "map_tiles/${style.id}/$z")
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
                // Try next zero-API-key tile mirror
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

@Composable
fun InteractiveHuecasMap(
    huecas: List<HuecaWithDistance>,
    selectedHuecaId: String?,
    userLocation: GeoPoint?,
    initialCenter: GeoPoint = userLocation ?: GeoUtils.DEFAULT_URBAN_CENTER,
    pickerMode: Boolean = false,
    pickedLocation: GeoPoint? = null,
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
    var zoomAnimJob by remember { mutableStateOf<Job?>(null) }
    var hasAutoCenteredOnGps by remember { mutableStateOf(userLocation != null) }
    val zoom = zoomState.coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)

    var mapStyle by remember { mutableStateOf(MapLayerStyle.STREETS) }
    var tileRetryNonce by remember { mutableIntStateOf(0) }
    var isLoadingTiles by remember { mutableStateOf(false) }
    var tileOffline by remember { mutableStateOf(false) }

    LaunchedEffect(userLocation, pickerMode) {
        if (userLocation != null && !pickerMode && !hasAutoCenteredOnGps) {
            centerLat = userLocation.latitude
            centerLng = userLocation.longitude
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
                centerLat = targetHueca.latitude
                centerLng = targetHueca.longitude
            }
        }
    }

    val tileCache = remember { mutableStateMapOf<String, ImageBitmap>() }
    val pulseTransition = rememberInfiniteTransition(label = "user_pulse")
    val pulseRadius by pulseTransition.animateFloat(
        initialValue = 14f,
        targetValue = 32f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_r"
    )

    fun animateZoomTo(targetZoom: Double) {
        val clamped = targetZoom.coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM).toFloat()
        zoomAnimJob?.cancel()
        zoomAnimJob = scope.launch {
            animate(
                initialValue = zoomState.toFloat(),
                targetValue = clamped,
                animationSpec = tween(durationMillis = 180)
            ) { value, _ ->
                zoomState = value.toDouble()
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(Color(0xFF1F2430))
            .testTag("interactive_huecas_map")
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val anyPressed = event.changes.any { it.pressed }
                        onMapTouchChanged(anyPressed)
                    }
                }
            }
            .pointerInput(pickerMode, tileRenderFactor) {
                detectTransformGestures(panZoomLock = false) { centroid, pan, gestureZoom, _ ->
                    zoomAnimJob?.cancel()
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
                    if (pickerMode) {
                        onLocationPicked(GeoPoint(centerLat, centerLng))
                    }
                }
            }
            .pointerInput(pickerMode, tileRenderFactor) {
                detectTapGestures(
                    onDoubleTap = { tapOffset ->
                        zoomAnimJob?.cancel()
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
                            centerLat = tappedGeo.latitude.coerceIn(-82.0, 82.0)
                            centerLng = tappedGeo.longitude
                            onLocationPicked(GeoPoint(centerLat, centerLng))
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
                                zoomAnimJob?.cancel()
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
        val scaledTilePx = (GeoUtils.TILE_SIZE * pxScale).toFloat()

        val (centerWorldX, centerWorldY) = GeoUtils.latLngToWorldPx(centerLat, centerLng, tileZoom.toDouble())
        val topLeftWorldX = centerWorldX - (widthPx / 2.0) / pxScale
        val topLeftWorldY = centerWorldY - (heightPx / 2.0) / pxScale

        val numTilesAxis = 1 shl tileZoom
        val minTileX = floor(topLeftWorldX / GeoUtils.TILE_SIZE).toInt()
        val maxTileX = floor((topLeftWorldX + widthPx / pxScale) / GeoUtils.TILE_SIZE).toInt()
        val minTileY = floor(topLeftWorldY / GeoUtils.TILE_SIZE).toInt().coerceIn(0, numTilesAxis - 1)
        val maxTileY = floor((topLeftWorldY + heightPx / pxScale) / GeoUtils.TILE_SIZE).toInt().coerceIn(0, numTilesAxis - 1)

        // Prefetch visible tiles concurrently with disk cache and progressive rendering
        LaunchedEffect(mapStyle, tileZoom, minTileX, maxTileX, minTileY, maxTileY, tileRetryNonce) {
            val allVisibleKeys = buildList {
                for (tx in minTileX..maxTileX) {
                    val wrappedX = ((tx % numTilesAxis) + numTilesAxis) % numTilesAxis
                    for (ty in minTileY..maxTileY) {
                        val key = "${mapStyle.id}/$tileZoom/$wrappedX/$ty"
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
                            if (tileCache.size > 140) {
                                val firstKey = tileCache.keys.firstOrNull { !it.startsWith("${mapStyle.id}/$tileZoom/") }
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

        // Vivid, always-visible urban vector street map fallback
        val blockDark = Color(0xFF272D3D)
        val blockAlt = Color(0xFF2D3447)
        val parkFill = Color(0xFF1E3F35)
        val waterFill = Color(0xFF1A3A52)
        val streetColor = Color(0xFF424B63)
        val avenueColor = Color(0xFF6B5D45)
        val avenueCenterLine = Color(0xFFE5A93C)
        val primaryColor = MaterialTheme.colorScheme.primary
        val tertiaryColor = MaterialTheme.colorScheme.tertiary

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
                    val left = originX + c * step + 5f
                    val top = originY + r * step + 5f
                    val blockSize = (step - 10f).coerceAtLeast(12f)
                    val hash = ((c * 73856093) xor (r * 19349663)) and 0x7
                    val color = when {
                        hash == 0 -> parkFill
                        hash % 2 == 0 -> blockAlt
                        else -> blockDark
                    }
                    drawRect(
                        color = color,
                        topLeft = Offset(left, top),
                        size = Size(blockSize, blockSize)
                    )
                }
            }

            val riverPath = Path().apply {
                moveTo(-40f, size.height * 0.72f)
                quadraticTo(
                    size.width * 0.45f,
                    size.height * 0.56f,
                    size.width + 40f,
                    size.height * 0.34f
                )
            }
            drawPath(
                path = riverPath,
                color = waterFill.copy(alpha = 0.7f),
                style = Stroke(width = (22f * (2.0.pow(zoom - tileZoom)).toFloat()).coerceIn(14f, 40f))
            )

            for (c in startCol..endCol) {
                val x = originX + c * step
                val isAvenue = ((c % 3) + 3) % 3 == 0
                drawLine(
                    color = if (isAvenue) avenueColor else streetColor,
                    start = Offset(x, 0f),
                    end = Offset(x, size.height),
                    strokeWidth = if (isAvenue) 10f else 4f
                )
                if (isAvenue) {
                    drawLine(
                        color = avenueCenterLine.copy(alpha = 0.55f),
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = 1.8f
                    )
                }
            }
            for (r in startRow..endRow) {
                val y = originY + r * step
                val isAvenue = ((r % 3) + 3) % 3 == 0
                drawLine(
                    color = if (isAvenue) avenueColor else streetColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = if (isAvenue) 10f else 4f
                )
                if (isAvenue) {
                    drawLine(
                        color = avenueCenterLine.copy(alpha = 0.55f),
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = 1.8f
                    )
                }
            }

            // Real raster map tiles layer with seamless parent-tile upscaling during zoom
            for (tx in minTileX..maxTileX) {
                val wrappedX = ((tx % numTilesAxis) + numTilesAxis) % numTilesAxis
                for (ty in minTileY..maxTileY) {
                    val leftPx = ((tx * GeoUtils.TILE_SIZE - topLeftWorldX) * pxScale).roundToInt()
                    val topPx = ((ty * GeoUtils.TILE_SIZE - topLeftWorldY) * pxScale).roundToInt()
                    val rightPx = (((tx + 1) * GeoUtils.TILE_SIZE - topLeftWorldX) * pxScale).roundToInt()
                    val bottomPx = (((ty + 1) * GeoUtils.TILE_SIZE - topLeftWorldY) * pxScale).roundToInt()
                    val dstW = (rightPx - leftPx).coerceAtLeast(1)
                    val dstH = (bottomPx - topPx).coerceAtLeast(1)

                    val exactKey = "${mapStyle.id}/$tileZoom/$wrappedX/$ty"
                    val exactBmp = tileCache[exactKey]
                    if (exactBmp != null) {
                        drawImage(
                            image = exactBmp,
                            dstOffset = IntOffset(leftPx, topPx),
                            dstSize = IntSize(dstW, dstH)
                        )
                    } else {
                        // Draw cached parent quadrant so zooming never flashes empty
                        for (depth in 1..4) {
                            val pz = tileZoom - depth
                            if (pz < MIN_MAP_ZOOM.toInt()) break
                            val pDiv = 1 shl depth
                            val px = wrappedX shr depth
                            val py = ty shr depth
                            val parentBmp = tileCache["${mapStyle.id}/$pz/$px/$py"]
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
                                    dstSize = IntSize(dstW, dstH)
                                )
                                break
                            }
                        }
                    }
                }
            }
        }

        // Ultra-light vignette for crisp pin contrast without obscuring street labels
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x0A110F16))
        )

        // User GPS Marker
        val activeUserGeo = userLocation ?: GeoUtils.DEFAULT_URBAN_CENTER
        val (userWX, userWY) = GeoUtils.latLngToWorldPx(
            activeUserGeo.latitude,
            activeUserGeo.longitude,
            zoom
        )
        val (cWX, cWY) = GeoUtils.latLngToWorldPx(centerLat, centerLng, zoom)
        val userScreenX = (widthPx / 2.0 + (userWX - cWX) * tileRenderFactor).toFloat()
        val userScreenY = (heightPx / 2.0 + (userWY - cWY) * tileRenderFactor).toFloat()

        Canvas(modifier = Modifier.fillMaxSize()) {
            if (userScreenX in -40f..(size.width + 40f) && userScreenY in -40f..(size.height + 40f)) {
                drawCircle(
                    color = tertiaryColor.copy(alpha = 0.30f),
                    radius = pulseRadius,
                    center = Offset(userScreenX, userScreenY)
                )
                drawCircle(
                    color = Color.White,
                    radius = 14f,
                    center = Offset(userScreenX, userScreenY)
                )
                drawCircle(
                    color = tertiaryColor,
                    radius = 9.5f,
                    center = Offset(userScreenX, userScreenY)
                )
            }
        }

        // Hueca Pins
        if (!pickerMode) {
            huecas.forEach { item ->
                val hueca = item.hueca
                val (hx, hy) = GeoUtils.latLngToWorldPx(hueca.latitude, hueca.longitude, zoom)
                val sx = (widthPx / 2.0 + (hx - cWX) * tileRenderFactor).roundToInt()
                val sy = (heightPx / 2.0 + (hy - cWY) * tileRenderFactor).roundToInt()

                if (sx in -120..(widthPx.toInt() + 120) && sy in -120..(heightPx.toInt() + 120)) {
                    val isSelected = hueca.id == selectedHuecaId
                    HuecaMapPin(
                        item = item,
                        isSelected = isSelected,
                        onClick = {
                            centerLat = hueca.latitude
                            centerLng = hueca.longitude
                            onSelectHueca(item)
                        },
                        modifier = Modifier
                            .offset {
                                val pinW = with(density) { (if (isSelected) 120.dp else 88.dp).roundToPx() }
                                val pinH = with(density) { 42.dp.roundToPx() }
                                IntOffset(sx - pinW / 2, sy - pinH)
                            }
                            .testTag("map_pin_${hueca.id}")
                    )
                }
            }
        } else {
            // Picker crosshair + selected pin in center
            val targetGeo = pickedLocation ?: GeoPoint(centerLat, centerLng)
            val (px, py) = GeoUtils.latLngToWorldPx(targetGeo.latitude, targetGeo.longitude, zoom)
            val sx = (widthPx / 2.0 + (px - cWX) * tileRenderFactor).roundToInt()
            val sy = (heightPx / 2.0 + (py - cWY) * tileRenderFactor).roundToInt()

            Canvas(modifier = Modifier.fillMaxSize()) {
                drawCircle(
                    color = primaryColor.copy(alpha = 0.35f),
                    radius = 28f,
                    center = Offset(sx.toFloat(), sy.toFloat()),
                    style = Stroke(width = 3f)
                )
            }
            Icon(
                imageVector = Icons.Filled.Place,
                contentDescription = "Ubicación seleccionada",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .offset {
                        val iconPx = with(density) { 42.dp.roundToPx() }
                        IntOffset(sx - iconPx / 2, sy - iconPx)
                    }
                    .size(42.dp)
            )
        }

        // Attribution & retry badge at bottom start (safe above bottom nav)
        if (!pickerMode) {
            Surface(
                onClick = { tileRetryNonce++ },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 4.dp,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, bottom = 14.dp)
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
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = when {
                            tileOffline -> "Modo vectorial • Reintentar"
                            isLoadingTiles -> "Cargando mapa (${mapStyle.label})..."
                            else -> "© OpenStreetMap • Esri"
                        },
                        style = MaterialTheme.typography.labelSmall
                    )
                }
            }
        }

        // Map Controls (Style Toggle, Zoom +, Level, -, Center GPS)
        val controlSize = if (pickerMode) 42.dp else 48.dp
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(if (pickerMode) 6.dp else 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (!pickerMode) {
                Surface(
                    shape = CircleShape,
                    color = if (mapStyle == MapLayerStyle.SATELLITE) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)
                    },
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    shadowElevation = 6.dp
                ) {
                    IconButton(
                        onClick = {
                            mapStyle = if (mapStyle == MapLayerStyle.STREETS) {
                                MapLayerStyle.SATELLITE
                            } else {
                                MapLayerStyle.STREETS
                            }
                        },
                        modifier = Modifier.size(controlSize).testTag("map_style_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Layers,
                            contentDescription = "Cambiar vista de mapa (${mapStyle.label})",
                            tint = if (mapStyle == MapLayerStyle.SATELLITE) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.primary
                            }
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 6.dp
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
                        Icon(Icons.Filled.Add, contentDescription = "Acercar mapa")
                    }
                    if (!pickerMode) {
                        HorizontalDivider(
                            modifier = Modifier.width(28.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
                        )
                        Text(
                            text = "${zoom.roundToInt()}x",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 2.dp)
                        )
                        HorizontalDivider(
                            modifier = Modifier.width(28.dp),
                            color = MaterialTheme.colorScheme.outlineVariant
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
                        Icon(Icons.Filled.Remove, contentDescription = "Alejar mapa")
                    }
                }
            }

            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 6.dp
            ) {
                IconButton(
                    onClick = {
                        val target = userLocation ?: GeoUtils.DEFAULT_URBAN_CENTER
                        centerLat = target.latitude
                        centerLng = target.longitude
                        hasAutoCenteredOnGps = true
                        animateZoomTo(15.0)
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
                        tint = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }
    }
}

@Composable
private fun HuecaMapPin(
    item: HuecaWithDistance,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hueca = item.hueca
    val bg = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val fg = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    val borderColor = if (isSelected) Color.White else MaterialTheme.colorScheme.primary

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier.clickable { onClick() }
    ) {
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = bg,
            border = BorderStroke(if (isSelected) 2.dp else 1.5.dp, borderColor),
            modifier = Modifier
                .shadow(if (isSelected) 10.dp else 4.dp, RoundedCornerShape(14.dp))
                .clip(RoundedCornerShape(14.dp))
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = cuisineIcon(hueca.cuisineType),
                    contentDescription = hueca.name,
                    tint = if (isSelected) fg else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(4.dp))
                if (isSelected) {
                    Text(
                        text = hueca.name,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = fg,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.width(68.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Star,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(12.dp)
                    )
                    Spacer(modifier = Modifier.width(2.dp))
                    Text(
                        text = if (hueca.promoActive && hueca.promoDiscountPercent > 0L) {
                            "-${hueca.promoDiscountPercent}%"
                        } else {
                            String.format(java.util.Locale.US, "%.1f", hueca.averageRating)
                        },
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (hueca.promoActive) MaterialTheme.colorScheme.secondary else fg
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .size(width = 3.dp, height = 6.dp)
                .background(borderColor)
        )
    }
}
