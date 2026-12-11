package com.example.ui

import android.os.Build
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.util.GeoPoint
import com.example.util.GeoUtils
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapLibreMapOptions
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import org.maplibre.android.style.layers.Property
import org.maplibre.android.style.layers.PropertyFactory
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

enum class MapLayerStyle(
    val id: String,
    val label: String,
    val styleUrl: String
) {
    LIGHT("light", "Urbano", "https://tiles.openfreemap.org/styles/positron")
}

object UberVectorMapConfig {
    fun styleUrls(): List<String> = MapLayerStyle.entries.map { it.styleUrl }

    fun isClutterLayer(layerId: String): Boolean {
        val lower = layerId.lowercase()
        return lower.contains("building") ||
            lower.contains("housenumber") ||
            lower.contains("house") ||
            lower.contains("poi")
    }
}

private fun isRobolectricEnvironment(): Boolean =
    Build.FINGERPRINT.equals("robolectric", ignoreCase = true) ||
        Build.PRODUCT.equals("robolectric", ignoreCase = true)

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
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val tileRenderFactor = density.density.coerceIn(1.0f, 1.85f).toDouble()

    val mapLibreReady = remember {
        if (isRobolectricEnvironment()) {
            false
        } else {
            runCatching {
                MapLibre.getInstance(context.applicationContext)
                true
            }.getOrDefault(false)
        }
    }

    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var styleReady by remember { mutableStateOf(false) }
    var styleFailed by remember { mutableStateOf(false) }
    var styleRetryNonce by remember { mutableIntStateOf(0) }
    var cameraTick by remember { mutableIntStateOf(0) }

    var centerLat by remember { mutableDoubleStateOf(initialCenter.latitude) }
    var centerLng by remember { mutableDoubleStateOf(initialCenter.longitude) }
    var zoomState by remember { mutableDoubleStateOf(if (pickerMode) 15.0 else 14.0) }
    var cameraAnimJob by remember { mutableStateOf<Job?>(null) }
    var flingJob by remember { mutableStateOf<Job?>(null) }
    var hasAutoCenteredOnGps by remember { mutableStateOf(userLocation != null) }
    var isMapDragging by remember { mutableStateOf(false) }
    val zoom = zoomState.coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)

    val mapStyle = MapLayerStyle.LIGHT

    val currentPickerMode by rememberUpdatedState(pickerMode)
    val currentOnLocationPicked by rememberUpdatedState(onLocationPicked)
    val currentOnMapTouchChanged by rememberUpdatedState(onMapTouchChanged)
    val currentOnMapBackgroundTap by rememberUpdatedState(onMapBackgroundTap)

    fun animateCameraTo(
        targetLat: Double,
        targetLng: Double,
        targetZoom: Double = zoomState,
        durationMs: Int = 360
    ) {
        val endLat = targetLat.coerceIn(-82.0, 82.0)
        val endZoom = targetZoom.coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
        val mlMap = mapLibreMap
        if (mapLibreReady && mlMap != null) {
            val pos = CameraPosition.Builder()
                .target(LatLng(endLat, targetLng))
                .zoom(endZoom)
                .tilt(if (pickerMode) 0.0 else mlMap.cameraPosition.tilt)
                .build()
            mlMap.animateCamera(CameraUpdateFactory.newCameraPosition(pos), durationMs)
            zoomState = endZoom
            centerLat = endLat
            centerLng = targetLng
            return
        }

        flingJob?.cancel()
        cameraAnimJob?.cancel()
        val startLat = centerLat
        val startLng = centerLng
        val startZoom = zoomState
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
        val mlMap = mapLibreMap
        if (mapLibreReady && mlMap != null) {
            zoomState = clamped
            mlMap.animateCamera(CameraUpdateFactory.zoomTo(clamped), 200)
            return
        }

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

    LaunchedEffect(userLocation, pickerMode, mapLibreMap) {
        if (userLocation != null && !pickerMode && !hasAutoCenteredOnGps) {
            animateCameraTo(userLocation.latitude, userLocation.longitude, zoomState, durationMs = 380)
            hasAutoCenteredOnGps = true
        }
    }

    LaunchedEffect(pickedLocation, pickerMode, mapLibreMap) {
        if (pickerMode && pickedLocation != null) {
            if (abs(pickedLocation.latitude - centerLat) > 1e-5 ||
                abs(pickedLocation.longitude - centerLng) > 1e-5
            ) {
                centerLat = pickedLocation.latitude
                centerLng = pickedLocation.longitude
                mapLibreMap?.moveCamera(
                    CameraUpdateFactory.newLatLng(
                        LatLng(pickedLocation.latitude, pickedLocation.longitude)
                    )
                )
            }
        }
    }

    LaunchedEffect(selectedHuecaId, pickerMode, mapLibreMap) {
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
                val mlMap = mapLibreMap
                if (mapLibreReady && mlMap != null && origin != null && spanKm in 0.08..20.0) {
                    val bounds = LatLngBounds.Builder()
                        .include(LatLng(origin.latitude, origin.longitude))
                        .include(LatLng(targetHueca.latitude, targetHueca.longitude))
                        .build()
                    val padH = with(density) { 64.dp.roundToPx() }
                    val padTop = with(density) { 148.dp.roundToPx() }
                    val padBottom = with(density) { (bottomOverlayPadding + 42.dp).roundToPx() }
                    mlMap.animateCamera(
                        CameraUpdateFactory.newLatLngBounds(bounds, padH, padTop, padH, padBottom),
                        440
                    )
                } else if (origin != null && spanKm in 0.15..12.0) {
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

    // Apply OpenFreeMap Uber Day / Night vector style & strip house/building/POI clutter layers
    LaunchedEffect(mapLibreMap, mapStyle, styleRetryNonce) {
        val mlMap = mapLibreMap ?: return@LaunchedEffect
        styleReady = false
        styleFailed = false
        mlMap.setStyle(Style.Builder().fromUri(mapStyle.styleUrl)) { style ->
            style.layers.forEach { layer ->
                if (UberVectorMapConfig.isClutterLayer(layer.id)) {
                    runCatching {
                        layer.setProperties(PropertyFactory.visibility(Property.NONE))
                    }
                }
            }
            styleReady = true
            styleFailed = false
            cameraTick++
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "user_pulse")
    val pulseRadiusDp by pulseTransition.animateFloat(
        initialValue = 13f,
        targetValue = 36f,
        animationSpec = infiniteRepeatable(
            animation = tween(1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_r"
    )
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.42f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1700, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulse_a"
    )
    val coreBreathScale by pulseTransition.animateFloat(
        initialValue = 0.92f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(1100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "core_breath"
    )

    val routeProgress = remember { Animatable(0f) }
    LaunchedEffect(selectedHuecaId) {
        if (selectedHuecaId != null && !pickerMode) {
            routeProgress.snapTo(0f)
            routeProgress.animateTo(1f, animationSpec = tween(480, easing = FastOutSlowInEasing))
        }
    }

    val isDarkMap = false
    val mapBgColor = Color(0xFFEAEDF2)

    var lastPanVelocityX by remember { mutableDoubleStateOf(0.0) }
    var lastPanVelocityY by remember { mutableDoubleStateOf(0.0) }
    var lastPanMillis by remember { mutableDoubleStateOf(0.0) }

    val boxGesturesModifier = if (!mapLibreReady || styleFailed) {
        Modifier
            .pointerInput(pickerMode) {
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        val anyPressed = event.changes.any { it.pressed }
                        currentOnMapTouchChanged(anyPressed)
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
                                        if (currentPickerMode) {
                                            currentOnLocationPicked(GeoPoint(centerLat, centerLng))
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

                    if (currentPickerMode) {
                        currentOnLocationPicked(GeoPoint(centerLat, centerLng))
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
                        if (currentPickerMode) {
                            currentOnLocationPicked(GeoPoint(centerLat, centerLng))
                        }
                        animateZoomTo(targetZoom)
                    },
                    onTap = { tapOffset ->
                        if (currentPickerMode) {
                            val currentZoom = zoomState
                            val halfW = size.width / 2.0
                            val halfH = size.height / 2.0
                            val (cx, cy) = GeoUtils.latLngToWorldPx(centerLat, centerLng, currentZoom)
                            val worldX = cx + (tapOffset.x.toDouble() - halfW) / tileRenderFactor
                            val worldY = cy + (tapOffset.y.toDouble() - halfH) / tileRenderFactor
                            val tappedGeo = GeoUtils.worldPxToLatLng(worldX, worldY, currentZoom)
                            currentOnLocationPicked(
                                GeoPoint(tappedGeo.latitude.coerceIn(-82.0, 82.0), tappedGeo.longitude)
                            )
                            animateCameraTo(tappedGeo.latitude, tappedGeo.longitude, currentZoom, durationMs = 260)
                        } else {
                            currentOnMapBackgroundTap()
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
    } else {
        Modifier
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .clipToBounds()
            .background(mapBgColor)
            .testTag("interactive_huecas_map")
            .then(boxGesturesModifier)
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        if (widthPx <= 0f || heightPx <= 0f) return@BoxWithConstraints

        // 1. Real Hardware-Accelerated MapLibre Vector Map (OpenFreeMap Uber Dark / Positron, NO Satellite, NO Houses)
        if (mapLibreReady) {
            val mapView = remember {
                val options = MapLibreMapOptions.createFromAttributes(context, null)
                    .textureMode(true)
                    .compassEnabled(false)
                    .logoEnabled(false)
                    .attributionEnabled(false)
                MapView(context, options).apply {
                    onCreate(null)
                    addOnDidFailLoadingMapListener {
                        styleFailed = true
                    }
                    addOnDidFinishLoadingStyleListener {
                        styleFailed = false
                    }
                    getMapAsync { mlMap ->
                        mlMap.setMinZoomPreference(MIN_MAP_ZOOM)
                        mlMap.setMaxZoomPreference(MAX_MAP_ZOOM)
                        mlMap.uiSettings.apply {
                            isCompassEnabled = false
                            isLogoEnabled = false
                            isAttributionEnabled = false
                            isZoomGesturesEnabled = true
                            isScrollGesturesEnabled = true
                            isRotateGesturesEnabled = true
                            isTiltGesturesEnabled = true
                            isDoubleTapGesturesEnabled = true
                            isQuickZoomGesturesEnabled = true
                        }
                        val initialCam = CameraPosition.Builder()
                            .target(LatLng(centerLat, centerLng))
                            .zoom(zoomState)
                            .tilt(if (currentPickerMode) 0.0 else 16.0)
                            .build()
                        mlMap.moveCamera(CameraUpdateFactory.newCameraPosition(initialCam))

                        mlMap.addOnCameraMoveStartedListener { reason ->
                            if (reason == MapLibreMap.OnCameraMoveStartedListener.REASON_API_GESTURE) {
                                isMapDragging = true
                                currentOnMapTouchChanged(true)
                            }
                        }
                        mlMap.addOnCameraMoveListener {
                            cameraTick++
                            val cam = mlMap.cameraPosition
                            zoomState = cam.zoom.coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
                            cam.target?.let { target ->
                                centerLat = target.latitude
                                centerLng = target.longitude
                            }
                        }
                        mlMap.addOnCameraIdleListener {
                            isMapDragging = false
                            currentOnMapTouchChanged(false)
                            cameraTick++
                            val cam = mlMap.cameraPosition
                            zoomState = cam.zoom.coerceIn(MIN_MAP_ZOOM, MAX_MAP_ZOOM)
                            cam.target?.let { target ->
                                centerLat = target.latitude
                                centerLng = target.longitude
                                if (currentPickerMode) {
                                    currentOnLocationPicked(GeoPoint(target.latitude, target.longitude))
                                }
                            }
                        }
                        mlMap.addOnMapClickListener { latLng ->
                            if (currentPickerMode) {
                                mlMap.animateCamera(CameraUpdateFactory.newLatLng(latLng), 260)
                                currentOnLocationPicked(GeoPoint(latLng.latitude, latLng.longitude))
                                true
                            } else {
                                currentOnMapBackgroundTap()
                                true
                            }
                        }
                        mapLibreMap = mlMap
                    }
                }
            }

            DisposableEffect(lifecycleOwner, mapView) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_START -> mapView.onStart()
                        Lifecycle.Event.ON_RESUME -> mapView.onResume()
                        Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                        Lifecycle.Event.ON_STOP -> mapView.onStop()
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
                    mapView.onStart()
                }
                if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) {
                    mapView.onResume()
                }
                onDispose {
                    lifecycleOwner.lifecycle.removeObserver(observer)
                    mapView.onPause()
                    mapView.onStop()
                    mapView.onDestroy()
                }
            }

            AndroidView(
                factory = { mapView },
                modifier = Modifier.fillMaxSize()
            )
        }

        // Read cameraTick so overlays follow pan/zoom/tilt at 60fps
        val activeTick = cameraTick
        val activeMlMap = if (mapLibreReady && styleReady && !styleFailed) mapLibreMap else null

        val tileZoom = floor(zoom).toInt().coerceIn(MIN_MAP_ZOOM.toInt(), MAX_MAP_ZOOM.toInt())
        val pxScale = 2.0.pow(zoom - tileZoom) * tileRenderFactor
        val (centerWorldX, centerWorldY) = GeoUtils.latLngToWorldPx(centerLat, centerLng, tileZoom.toDouble())
        val topLeftWorldX = centerWorldX - (widthPx / 2.0) / pxScale
        val topLeftWorldY = centerWorldY - (heightPx / 2.0) / pxScale
        val (cWX, cWY) = GeoUtils.latLngToWorldPx(centerLat, centerLng, zoom)

        fun projectGeo(lat: Double, lng: Double): Offset {
            val mlMap = activeMlMap
            if (mlMap != null && activeTick >= 0) {
                val pt = runCatching { mlMap.projection.toScreenLocation(LatLng(lat, lng)) }.getOrNull()
                if (pt != null && pt.x.isFinite() && pt.y.isFinite()) {
                    return Offset(pt.x, pt.y)
                }
            }
            val (wx, wy) = GeoUtils.latLngToWorldPx(lat, lng, zoom)
            return Offset(
                (widthPx / 2.0 + (wx - cWX) * tileRenderFactor).toFloat(),
                (heightPx / 2.0 + (wy - cWY) * tileRenderFactor).toFloat()
            )
        }

        val activeUserGeo = userLocation ?: GeoUtils.DEFAULT_URBAN_CENTER
        val userPos = projectGeo(activeUserGeo.latitude, activeUserGeo.longitude)

        val selectedItem = if (!pickerMode && !selectedHuecaId.isNullOrBlank()) {
            huecas.firstOrNull { it.hueca.id == selectedHuecaId }
        } else {
            null
        }
        val selectedPos = selectedItem?.let { projectGeo(it.hueca.latitude, it.hueca.longitude) }

        val uberRouteGlow = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.28f)
        val uberRouteStroke = if (isDarkMap) Color(0xFFFFFFFF) else Color(0xFF111318)
        val uberRouteAccent = MaterialTheme.colorScheme.primary
        val userBeaconColor = Color(0xFF276EF1)

        // 2. Clean minimalist road fallback (only drawn before vector style loads / on Robolectric JVM — NO blocky house grids!)
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (activeMlMap == null) {
                val parkTint = if (isDarkMap) Color(0xFF162421) else Color(0xFFDCECD9)
                val waterColor = if (isDarkMap) Color(0xFF0E1B2A) else Color(0xFFC5DFF5)
                val roadMinor = if (isDarkMap) Color(0xFF1E242F) else Color(0xFFFBFBFB)
                val roadArterial = if (isDarkMap) Color(0xFF2B3342) else Color(0xFFFFFFFF)

                val step = (108f * (2.0.pow(zoom - tileZoom)).toFloat()).coerceAtLeast(42f)
                val originX = (-(topLeftWorldX * pxScale)).toFloat()
                val originY = (-(topLeftWorldY * pxScale)).toFloat()
                val startCol = floor(-originX / step).toInt() - 1
                val endCol = floor((size.width - originX) / step).toInt() + 1
                val startRow = floor(-originY / step).toInt() - 1
                val endRow = floor((size.height - originY) / step).toInt() + 1

                // Soft park wash without square house footprints
                drawCircle(
                    color = parkTint,
                    radius = size.minDimension * 0.26f,
                    center = Offset(size.width * 0.22f, size.height * 0.34f)
                )
                drawCircle(
                    color = parkTint,
                    radius = size.minDimension * 0.22f,
                    center = Offset(size.width * 0.78f, size.height * 0.62f)
                )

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
                    color = waterColor.copy(alpha = 0.85f),
                    style = Stroke(width = 24f, cap = StrokeCap.Round)
                )

                for (c in startCol..endCol) {
                    val x = originX + c * step
                    val isAvenue = ((c % 3) + 3) % 3 == 0
                    drawLine(
                        color = if (isAvenue) roadArterial else roadMinor,
                        start = Offset(x, 0f),
                        end = Offset(x, size.height),
                        strokeWidth = if (isAvenue) 7.5f else 2.5f
                    )
                }
                for (r in startRow..endRow) {
                    val y = originY + r * step
                    val isAvenue = ((r % 3) + 3) % 3 == 0
                    drawLine(
                        color = if (isAvenue) roadArterial else roadMinor,
                        start = Offset(0f, y),
                        end = Offset(size.width, y),
                        strokeWidth = if (isAvenue) 7.5f else 2.5f
                    )
                }
            }

            // Uber curved route arc connecting user GPS beacon & selected destination
            if (selectedPos != null && !pickerMode) {
                val start = userPos
                val end = selectedPos
                val distPx = hypot(end.x - start.x, end.y - start.y)
                if (distPx > 24f) {
                    val mid = Offset((start.x + end.x) / 2f, (start.y + end.y) / 2f)
                    val lift = min(distPx * 0.24f, 95f)
                    val control = Offset(mid.x, mid.y - lift)
                    val t = routeProgress.value.coerceIn(0f, 1f)
                    val q0 = Offset(start.x + (control.x - start.x) * t, start.y + (control.y - start.y) * t)
                    val q1 = Offset(control.x + (end.x - control.x) * t, control.y + (end.y - control.y) * t)
                    val curEnd = Offset(q0.x + (q1.x - q0.x) * t, q0.y + (q1.y - q0.y) * t)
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

            // Modern Uber-style royal blue GPS puck (properly dp-scaled so it's bold & crisp on high-DPI screens)
            val beaconMarginPx = 44.dp.toPx()
            if (userPos.x in -beaconMarginPx..(size.width + beaconMarginPx) &&
                userPos.y in -beaconMarginPx..(size.height + beaconMarginPx)
            ) {
                val pulsePx = pulseRadiusDp.dp.toPx()
                val haloPx = 24.dp.toPx()
                val ringOuterPx = 12.5.dp.toPx()
                val corePx = 8.2.dp.toPx() * coreBreathScale

                // Expanding radar wave + crisp outer stroke
                drawCircle(
                    color = userBeaconColor.copy(alpha = pulseAlpha * 0.45f),
                    radius = pulsePx,
                    center = userPos
                )
                drawCircle(
                    color = userBeaconColor.copy(alpha = pulseAlpha),
                    radius = pulsePx,
                    center = userPos,
                    style = Stroke(width = 1.6.dp.toPx())
                )
                // Radial GPS accuracy glow
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            userBeaconColor.copy(alpha = 0.28f),
                            userBeaconColor.copy(alpha = 0.10f),
                            Color.Transparent
                        ),
                        center = userPos,
                        radius = haloPx
                    ),
                    radius = haloPx,
                    center = userPos
                )
                // Soft elevation shadow behind the puck
                drawCircle(
                    color = Color.Black.copy(alpha = 0.22f),
                    radius = ringOuterPx + 1.5.dp.toPx(),
                    center = Offset(userPos.x, userPos.y + 1.8.dp.toPx())
                )
                // Crisp white halo ring
                drawCircle(
                    color = Color.White,
                    radius = ringOuterPx,
                    center = userPos
                )
                // Subtle slate outer border for contrast on light Positron streets
                drawCircle(
                    color = Color(0xFFCBD5E1),
                    radius = ringOuterPx,
                    center = userPos,
                    style = Stroke(width = 1.dp.toPx())
                )
                // Modern gradient royal-blue core
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFF5A9BFF),
                            userBeaconColor,
                            Color(0xFF174EA6)
                        ),
                        center = Offset(userPos.x - 2.dp.toPx(), userPos.y - 2.dp.toPx()),
                        radius = corePx * 1.3f
                    ),
                    radius = corePx,
                    center = userPos
                )
                // Inner specular highlight dot
                drawCircle(
                    color = Color.White.copy(alpha = 0.65f),
                    radius = 2.dp.toPx(),
                    center = Offset(userPos.x - 2.2.dp.toPx(), userPos.y - 2.2.dp.toPx())
                )
            }
        }

        // Route midpoint ETA chip
        if (selectedItem != null && selectedPos != null && !pickerMode) {
            val midX = ((userPos.x + selectedPos.x) / 2f).roundToInt()
            val distPx = hypot(selectedPos.x - userPos.x, selectedPos.y - userPos.y)
            val arcPeakY = ((userPos.y + selectedPos.y) / 2f - min(distPx * 0.14f, 52f)).roundToInt()
            if (distPx > 90f &&
                midX in 60..(widthPx.toInt() - 60) &&
                arcPeakY in 60..(heightPx.toInt() - 160)
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = Color(0xFF111318),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.24f)),
                    shadowElevation = 6.dp,
                    modifier = Modifier.offset {
                        val pillW = with(density) { 88.dp.roundToPx() }
                        val pillH = with(density) { 26.dp.roundToPx() }
                        IntOffset(midX - pillW / 2, arcPeakY - pillH / 2)
                    }
                ) {
                    Text(
                        text = formatUberEta(selectedItem.distanceKm),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = Color.White,
                        maxLines = 1,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // 3. Hueca Destination Pins OR Uber Floating Pickup Center Pin
        if (!pickerMode) {
            huecas.forEach { item ->
                val hueca = item.hueca
                val pos = projectGeo(hueca.latitude, hueca.longitude)
                val sx = pos.x.roundToInt()
                val sy = pos.y.roundToInt()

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

        // Clean attribution / vector engine status chip (bottom start)
        if (!pickerMode) {
            Surface(
                onClick = { styleRetryNonce++ },
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.94f),
                border = BorderStroke(1.dp, Color(0xFFD6DBE3)),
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
                        imageVector = if (styleFailed) Icons.Filled.Refresh else Icons.Filled.Explore,
                        contentDescription = "Estado del mapa",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(
                        text = when {
                            styleFailed -> "Modo guía • Reintentar"
                            mapLibreReady && !styleReady -> "Cargando mapa..."
                            else -> "Uber Map • Urbano"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF111318)
                    )
                }
            }
        }

        // Right-edge Uber Circular Controls (Zoom + GPS only — clean light Uber style)
        val controlSize = if (pickerMode) 42.dp else 48.dp
        val controlBg = Color.White.copy(alpha = 0.96f)
        val controlFg = Color(0xFF111318)
        val controlBorder = Color(0xFFD6DBE3)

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
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .background(pillFg, RoundedCornerShape(3.dp))
                    .padding(3.dp)
                    .background(MaterialTheme.colorScheme.primary, RoundedCornerShape(1.5.dp))
            )
        } else {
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
