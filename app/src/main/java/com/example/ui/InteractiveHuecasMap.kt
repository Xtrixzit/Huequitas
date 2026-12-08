package com.example.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.example.util.GeoPoint
import com.example.util.GeoUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt

private object MapTileLoader {
    private val client = OkHttpClient.Builder().build()

    suspend fun fetchTile(z: Int, x: Int, y: Int): ImageBitmap? = withContext(Dispatchers.IO) {
        try {
            val n = 1 shl z
            val wrappedX = ((x % n) + n) % n
            if (y < 0 || y >= n) return@withContext null
            val url = "https://a.basemaps.cartocdn.com/rastertiles/voyager/$z/$wrappedX/$y.png"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "HuequitasAndroidApp/1.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val bytes = response.body?.bytes() ?: return@withContext null
                val opts = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
            }
        } catch (_: Exception) {
            null
        }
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
    modifier: Modifier = Modifier
) {
    var centerLat by remember { mutableDoubleStateOf(initialCenter.latitude) }
    var centerLng by remember { mutableDoubleStateOf(initialCenter.longitude) }
    var zoom by remember { mutableDoubleStateOf(if (pickerMode) 15.2 else 14.2) }

    LaunchedEffect(userLocation) {
        if (userLocation != null && !pickerMode) {
            centerLat = userLocation.latitude
            centerLng = userLocation.longitude
        }
    }

    val tileCache = remember { mutableStateMapOf<String, ImageBitmap>() }
    val pulseTransition = rememberInfiniteTransition(label = "user_pulse")
    val pulseRadius by pulseTransition.animateFloat(
        initialValue = 12f,
        targetValue = 28f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_r"
    )

    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(Color(0xFF17151E))
            .pointerInput(pickerMode) {
                detectTransformGestures { _, pan, gestureZoom, _ ->
                    val newZoom = (zoom + kotlin.math.ln(gestureZoom.toDouble()) / kotlin.math.ln(2.0))
                        .coerceIn(11.5, 17.8)
                    val (cx, cy) = GeoUtils.latLngToWorldPx(centerLat, centerLng, newZoom)
                    val nextCenter = GeoUtils.worldPxToLatLng(
                        cx - pan.x.toDouble(),
                        cy - pan.y.toDouble(),
                        newZoom
                    )
                    zoom = newZoom
                    centerLat = nextCenter.latitude
                    centerLng = nextCenter.longitude
                    if (pickerMode) {
                        onLocationPicked(nextCenter)
                    }
                }
            }
            .pointerInput(pickerMode) {
                detectTapGestures(
                    onDoubleTap = {
                        zoom = (zoom + 1.0).coerceAtMost(17.8)
                    },
                    onTap = { tapOffset ->
                        if (pickerMode) {
                            val halfW = size.width / 2.0
                            val halfH = size.height / 2.0
                            val (cx, cy) = GeoUtils.latLngToWorldPx(centerLat, centerLng, zoom)
                            val worldX = cx + (tapOffset.x - halfW)
                            val worldY = cy + (tapOffset.y - halfH)
                            val tappedGeo = GeoUtils.worldPxToLatLng(worldX, worldY, zoom)
                            centerLat = tappedGeo.latitude
                            centerLng = tappedGeo.longitude
                            onLocationPicked(tappedGeo)
                        }
                    }
                )
            }
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val tileZoom = floor(zoom).toInt().coerceIn(11, 17)
        val zoomScale = 2.0.pow(zoom - tileZoom)
        val scaledTilePx = (GeoUtils.TILE_SIZE * zoomScale).toFloat()

        val (centerWorldX, centerWorldY) = GeoUtils.latLngToWorldPx(centerLat, centerLng, tileZoom.toDouble())
        val topLeftWorldX = centerWorldX - (widthPx / 2.0) / zoomScale
        val topLeftWorldY = centerWorldY - (heightPx / 2.0) / zoomScale

        val minTileX = floor(topLeftWorldX / GeoUtils.TILE_SIZE).toInt()
        val maxTileX = floor((topLeftWorldX + widthPx / zoomScale) / GeoUtils.TILE_SIZE).toInt()
        val minTileY = floor(topLeftWorldY / GeoUtils.TILE_SIZE).toInt()
        val maxTileY = floor((topLeftWorldY + heightPx / zoomScale) / GeoUtils.TILE_SIZE).toInt()

        // Prefetch visible tiles asynchronously
        LaunchedEffect(tileZoom, minTileX, maxTileX, minTileY, maxTileY) {
            for (tx in minTileX..maxTileX) {
                for (ty in minTileY..maxTileY) {
                    val key = "$tileZoom/$tx/$ty"
                    if (!tileCache.containsKey(key)) {
                        val bmp = MapTileLoader.fetchTile(tileZoom, tx, ty)
                        if (bmp != null) {
                            tileCache[key] = bmp
                        }
                    }
                }
            }
        }

        // Styled urban fallback grid canvas
        val streetColor = Color(0xFF282433)
        val avenueColor = Color(0xFF353046)
        val primaryColor = MaterialTheme.colorScheme.primary
        val tertiaryColor = MaterialTheme.colorScheme.tertiary

        Canvas(modifier = Modifier.fillMaxSize()) {
            val step = 64f * zoomScale.toFloat()
            val offsetX = (-(topLeftWorldX * zoomScale) % step).toFloat()
            val offsetY = (-(topLeftWorldY * zoomScale) % step).toFloat()

            var gx = offsetX
            var colIndex = 0
            while (gx < size.width) {
                drawLine(
                    color = if (colIndex % 3 == 0) avenueColor else streetColor,
                    start = Offset(gx, 0f),
                    end = Offset(gx, size.height),
                    strokeWidth = if (colIndex % 3 == 0) 4f else 1.5f
                )
                gx += step
                colIndex++
            }
            var gy = offsetY
            var rowIndex = 0
            while (gy < size.height) {
                drawLine(
                    color = if (rowIndex % 3 == 0) avenueColor else streetColor,
                    start = Offset(0f, gy),
                    end = Offset(size.width, gy),
                    strokeWidth = if (rowIndex % 3 == 0) 4f else 1.5f
                )
                gy += step
                rowIndex++
            }
        }

        // Real raster map tiles layer
        for (tx in minTileX..maxTileX) {
            for (ty in minTileY..maxTileY) {
                val key = "$tileZoom/$tx/$ty"
                val tileBmp = tileCache[key]
                if (tileBmp != null) {
                    val leftPx = ((tx * GeoUtils.TILE_SIZE - topLeftWorldX) * zoomScale).roundToInt()
                    val topPx = ((ty * GeoUtils.TILE_SIZE - topLeftWorldY) * zoomScale).roundToInt()
                    val tileSizeDp = with(density) { (scaledTilePx + 1f).toDp() }
                    Image(
                        bitmap = tileBmp,
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .offset { IntOffset(leftPx, topPx) }
                            .size(tileSizeDp)
                    )
                }
            }
        }

        // Subtle urban vignette tint for high-contrast pin legibility
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color(0x18110F16))
        )

        // User GPS Marker
        val activeUserGeo = userLocation ?: GeoUtils.DEFAULT_URBAN_CENTER
        val (userWX, userWY) = GeoUtils.latLngToWorldPx(
            activeUserGeo.latitude,
            activeUserGeo.longitude,
            zoom
        )
        val (cWX, cWY) = GeoUtils.latLngToWorldPx(centerLat, centerLng, zoom)
        val userScreenX = (widthPx / 2.0 + (userWX - cWX)).toFloat()
        val userScreenY = (heightPx / 2.0 + (userWY - cWY)).toFloat()

        Canvas(modifier = Modifier.fillMaxSize()) {
            if (userScreenX in -40f..(size.width + 40f) && userScreenY in -40f..(size.height + 40f)) {
                drawCircle(
                    color = tertiaryColor.copy(alpha = 0.25f),
                    radius = pulseRadius,
                    center = Offset(userScreenX, userScreenY)
                )
                drawCircle(
                    color = Color.White,
                    radius = 13f,
                    center = Offset(userScreenX, userScreenY)
                )
                drawCircle(
                    color = tertiaryColor,
                    radius = 9f,
                    center = Offset(userScreenX, userScreenY)
                )
            }
        }

        // Hueca Pins
        if (!pickerMode) {
            huecas.forEach { item ->
                val hueca = item.hueca
                val (hx, hy) = GeoUtils.latLngToWorldPx(hueca.latitude, hueca.longitude, zoom)
                val sx = (widthPx / 2.0 + (hx - cWX)).roundToInt()
                val sy = (heightPx / 2.0 + (hy - cWY)).roundToInt()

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
            val sx = (widthPx / 2.0 + (px - cWX)).roundToInt()
            val sy = (heightPx / 2.0 + (py - cWY)).roundToInt()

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

        // Map Controls (Zoom +, -, Center GPS)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 6.dp
            ) {
                Column {
                    IconButton(
                        onClick = { zoom = (zoom + 0.8).coerceAtMost(17.8) },
                        modifier = Modifier.size(48.dp).testTag("map_zoom_in")
                    ) {
                        Icon(Icons.Filled.Add, contentDescription = "Acercar mapa")
                    }
                    IconButton(
                        onClick = { zoom = (zoom - 0.8).coerceAtLeast(11.5) },
                        modifier = Modifier.size(48.dp).testTag("map_zoom_out")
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
                        zoom = 15.2
                        onRequestCenterLocation()
                        if (pickerMode) {
                            onLocationPicked(target)
                        }
                    },
                    modifier = Modifier.size(48.dp).testTag("map_center_gps")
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
