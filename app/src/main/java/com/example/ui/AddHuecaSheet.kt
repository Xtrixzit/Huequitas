package com.example.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.CuisineType
import com.example.data.PriceRange
import com.example.util.GeoPoint
import com.example.util.GeoUtils
import com.example.util.ImageUtils
import com.example.util.NavigationIntents
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AddHuecaSheet(
    userLocation: GeoPoint?,
    isSubmitting: Boolean,
    errorMessage: String? = null,
    isOnline: Boolean = true,
    onClearError: () -> Unit = {},
    onRequestGpsLocation: () -> Unit,
    onCreateHueca: (
        name: String,
        cuisine: CuisineType,
        priceRange: PriceRange,
        neighborhood: String,
        address: String,
        description: String,
        hoursText: String,
        open24h: Boolean,
        promoActive: Boolean,
        promoTitle: String,
        promoDiscountPercent: Int,
        promoCode: String?,
        googleMapsLink: String?,
        latitude: Double,
        longitude: Double,
        initialRating: Int,
        initialReviewComment: String,
        photoBase64: String?
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scrollState = rememberScrollState()

    var name by remember { mutableStateOf("") }
    var neighborhood by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var hoursText by remember { mutableStateOf("18:00 - 02:00") }
    var open24h by remember { mutableStateOf(false) }
    var promoActive by remember { mutableStateOf(false) }
    var promoTitle by remember { mutableStateOf("") }
    var promoDiscountPercent by remember { mutableIntStateOf(20) }
    var promoCode by remember { mutableStateOf("") }
    var googleMapsLink by remember { mutableStateOf("") }
    var selectedCuisine by remember { mutableStateOf(CuisineType.TIPICA) }
    var selectedPrice by remember { mutableStateOf(PriceRange.BUDGET) }
    var initialRating by remember { mutableIntStateOf(5) }
    var initialReview by remember { mutableStateOf("") }
    var pickedLocation by remember {
        mutableStateOf(userLocation ?: GeoUtils.DEFAULT_URBAN_CENTER)
    }
    var hasManuallyPickedLocation by remember { mutableStateOf(false) }
    var pendingGpsSync by remember { mutableStateOf(userLocation == null) }
    var isInteractingWithMap by remember { mutableStateOf(false) }
    var photoBase64 by remember { mutableStateOf<String?>(null) }
    var isProcessingPhoto by remember { mutableStateOf(false) }
    var photoError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(userLocation) {
        if (userLocation != null && (!hasManuallyPickedLocation || pendingGpsSync)) {
            pickedLocation = userLocation
            pendingGpsSync = false
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
        onResult = { uri ->
            if (uri != null) {
                isProcessingPhoto = true
                photoError = null
                scope.launch {
                    val compressed = ImageUtils.compressUriToBase64(context, uri)
                    if (compressed == null) {
                        photoError = "No se pudo procesar la imagen seleccionada. Prueba con otra foto."
                    } else {
                        photoBase64 = compressed
                    }
                    isProcessingPhoto = false
                }
            }
        }
    )

    val isInvalidMapsLink = googleMapsLink.isNotBlank() &&
        !NavigationIntents.isValidGoogleMapsLinkOrPlaceId(googleMapsLink)

    val missingFields = buildList {
        if (name.trim().length < 2) add("Nombre (mín. 2 letras)")
        if (neighborhood.trim().isEmpty()) add("Barrio / Sector")
        if (address.trim().length < 2) add("Dirección")
        if (promoActive && promoTitle.trim().isEmpty()) add("Descripción de la promo")
        if (isInvalidMapsLink) add("Enlace de Google Maps válido")
    }

    val canSubmit = missingFields.isEmpty() &&
        isOnline &&
        !isSubmitting &&
        !isProcessingPhoto

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState, enabled = !isInteractingWithMap)
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp)
        ) {
            Text(
                text = "Registrar nueva huequita",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "Comparte ese rincón escondido que todos deberían probar",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Toca o mueve el mapa para ubicar el pin",
                        style = MaterialTheme.typography.labelLarge
                    )
                    Text(
                        text = when {
                            pendingGpsSync && userLocation == null -> "Obteniendo GPS o toca manualmente"
                            hasManuallyPickedLocation -> "Ubicación personalizada en el mapa"
                            else -> "Centrado en tu ubicación GPS"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                OutlinedButton(
                    onClick = {
                        hasManuallyPickedLocation = false
                        pendingGpsSync = true
                        onClearError()
                        onRequestGpsLocation()
                        userLocation?.let {
                            pickedLocation = it
                            pendingGpsSync = false
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.testTag("use_gps_pin_button")
                ) {
                    Icon(Icons.Filled.MyLocation, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Mi GPS")
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(224.dp)
                    .clip(RoundedCornerShape(18.dp))
            ) {
                InteractiveHuecasMap(
                    huecas = emptyList(),
                    selectedHuecaId = null,
                    userLocation = userLocation,
                    initialCenter = pickedLocation,
                    pickerMode = true,
                    pickedLocation = pickedLocation,
                    onLocationPicked = {
                        hasManuallyPickedLocation = true
                        pendingGpsSync = false
                        pickedLocation = it
                        onClearError()
                    },
                    onRequestCenterLocation = {
                        hasManuallyPickedLocation = false
                        pendingGpsSync = true
                        onRequestGpsLocation()
                    },
                    onMapTouchChanged = { touching ->
                        isInteractingWithMap = touching
                    }
                )
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(8.dp)
                ) {
                    Text(
                        text = String.format(java.util.Locale.US, "%.4f, %.4f", pickedLocation.latitude, pickedLocation.longitude),
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .testTag("picked_coordinates_label")
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = name,
                onValueChange = { if (it.length <= 80) name = it },
                label = { Text("Nombre de la hueca *") },
                placeholder = { Text("Ej. Los Hornados de la Esquina") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("input_hueca_name")
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = neighborhood,
                    onValueChange = { if (it.length <= 80) neighborhood = it },
                    label = { Text("Barrio / Sector *") },
                    placeholder = { Text("La Floresta") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f).testTag("input_hueca_neighborhood")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { if (it.length <= 160) address = it },
                    label = { Text("Dirección *") },
                    placeholder = { Text("Calle y esquina") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1.2f).testTag("input_hueca_address")
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text("Tipo de cocina", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CuisineType.entries.forEach { cuisine ->
                    FilterChip(
                        selected = selectedCuisine == cuisine,
                        onClick = { selectedCuisine = cuisine },
                        label = { Text(cuisine.shortLabel) },
                        leadingIcon = {
                            Icon(
                                imageVector = cuisineIcon(cuisine),
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text("Rango de precio", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PriceRange.entries.forEach { price ->
                    FilterChip(
                        selected = selectedPrice == price,
                        onClick = { selectedPrice = price },
                        label = { Text(price.label) },
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = if (open24h) "24 horas" else hoursText,
                    onValueChange = { if (it.length <= 60) hoursText = it },
                    enabled = !open24h,
                    label = { Text("Horario") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.weight(1f)
                )
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("24h", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                    Switch(
                        checked = open24h,
                        onCheckedChange = { open24h = it }
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                border = BorderStroke(
                    1.dp,
                    if (promoActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LocalOffer,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("Promo o descuento de combo", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Notifica a usuarios cercanos",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = promoActive,
                            onCheckedChange = { promoActive = it },
                            modifier = Modifier.testTag("switch_hueca_promo")
                        )
                    }

                    if (promoActive) {
                        Spacer(modifier = Modifier.height(10.dp))
                        OutlinedTextField(
                            value = promoTitle,
                            onValueChange = { if (it.length <= 100) promoTitle = it },
                            label = { Text("Describe el combo o descuento *") },
                            placeholder = { Text("Ej. 2x1 en combo parrillero + bebida") },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("input_promo_title")
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text("Descuento %", style = MaterialTheme.typography.labelMedium)
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            listOf(10, 15, 20, 30, 50).forEach { pct ->
                                FilterChip(
                                    selected = promoDiscountPercent == pct,
                                    onClick = { promoDiscountPercent = pct },
                                    label = { Text("-$pct%") }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                        OutlinedTextField(
                            value = promoCode,
                            onValueChange = { raw ->
                                val filtered = raw.uppercase(java.util.Locale.US)
                                    .filter { it.isLetterOrDigit() || it == '_' || it == '-' }
                                    .take(40)
                                promoCode = filtered
                            },
                            label = { Text("Código promocional (opcional)") },
                            placeholder = { Text("Ej. HUECA20") },
                            supportingText = {
                                Text("Si existe un cupón, aparecerá en las alertas push para copiarlo")
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("input_promo_code")
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            OutlinedTextField(
                value = description,
                onValueChange = { if (it.length <= 500) description = it },
                label = { Text("¿Qué la hace especial?") },
                placeholder = { Text("Plato estrella, salsa secreta, porciones...") },
                minLines = 2,
                maxLines = 3,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("input_hueca_description")
            )

            Spacer(modifier = Modifier.height(10.dp))

            OutlinedTextField(
                value = googleMapsLink,
                onValueChange = { if (it.length <= 300) googleMapsLink = it },
                label = { Text("Enlace Google Maps o Place ID (opcional)") },
                placeholder = { Text("https://maps.app.goo.gl/... o ChIJ...") },
                isError = isInvalidMapsLink,
                supportingText = if (isInvalidMapsLink) {
                    { Text("Usa un enlace HTTPS de Google Maps o un Place ID (ChIJ...).") }
                } else {
                    null
                },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().testTag("input_google_maps_link")
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text("Tu calificación inicial y reseña", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (star in 1..5) {
                    IconButton(
                        onClick = { initialRating = star },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            imageVector = if (star <= initialRating) Icons.Filled.Star else Icons.Outlined.StarOutline,
                            contentDescription = "$star estrellas",
                            tint = if (star <= initialRating) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            OutlinedTextField(
                value = initialReview,
                onValueChange = { if (it.length <= 500) initialReview = it },
                label = { Text("Primera reseña (opcional)") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(12.dp))

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        photoPickerLauncher.launch(
                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                        )
                    },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.height(48.dp).testTag("pick_hueca_photo_button")
                ) {
                    Icon(Icons.Filled.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (photoBase64 != null) "Cambiar foto" else "Agregar foto")
                }

                if (isProcessingPhoto) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                } else if (photoBase64 != null) {
                    val bmp = remember(photoBase64) { ImageUtils.decodeBase64ToImageBitmap(photoBase64) }
                    if (bmp != null) {
                        Image(
                            bitmap = bmp,
                            contentDescription = "Foto seleccionada",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(56.dp)
                                .clip(RoundedCornerShape(12.dp))
                        )
                    }
                }
            }
            if (!photoError.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = photoError!!,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("add_hueca_photo_error")
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            if (!isOnline) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("add_hueca_offline_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.WifiOff,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Sin conexión a internet. Conéctate a Wi-Fi o datos móviles para guardar la huequita.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            if (!errorMessage.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .testTag("add_hueca_error_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.ErrorOutline,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = errorMessage,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                    }
                }
            }

            if (missingFields.isNotEmpty() && !isSubmitting) {
                Text(
                    text = "Completa para publicar: ${missingFields.joinToString(", ")}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .padding(bottom = 8.dp)
                        .testTag("add_hueca_missing_fields_hint")
                )
            }

            Button(
                onClick = {
                    onClearError()
                    onCreateHueca(
                        name,
                        selectedCuisine,
                        selectedPrice,
                        neighborhood,
                        address,
                        description,
                        hoursText,
                        open24h,
                        promoActive,
                        promoTitle,
                        promoDiscountPercent,
                        promoCode.trim().takeIf { it.isNotEmpty() },
                        googleMapsLink,
                        pickedLocation.latitude,
                        pickedLocation.longitude,
                        initialRating,
                        initialReview,
                        photoBase64
                    )
                },
                enabled = canSubmit,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("publish_hueca_button")
            ) {
                if (isSubmitting) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                } else {
                    Text(
                        text = "Publicar Huequita",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                }
            }
        }
    }
}
