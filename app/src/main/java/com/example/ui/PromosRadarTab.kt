package com.example.ui

import android.text.format.DateUtils
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.promo.DetectedPromo
import com.example.promo.PromoSourceCategory
import com.example.promo.RecognizedPromoApps
import com.example.util.GeoPoint
import com.example.util.GeoUtils
import com.example.util.NavigationIntents
import com.example.util.NetworkMonitor

private enum class PromoRadarFilter(val label: String) {
    ALL("Todas"),
    NEARBY_HUECAS("Locales cerca"),
    STORES("Tiendas"),
    DELIVERY("Delivery")
}

private sealed interface OrderPickerTarget {
    val promoCode: String?
    val headerTitle: String
    val subtitle: String

    data class External(val promo: DetectedPromo) : OrderPickerTarget {
        override val promoCode: String? get() = promo.promoCode
        override val headerTitle: String get() = "${promo.discountBadge} • ${promo.sourceAppName}"
        override val subtitle: String get() = promo.title
    }

    data class HuecaPromo(val item: HuecaWithDistance) : OrderPickerTarget {
        override val promoCode: String? get() = item.hueca.cleanPromoCode
        override val headerTitle: String get() = "${item.hueca.promoBadgeText} • ${item.hueca.name}"
        override val subtitle: String get() = item.hueca.promoTitle.ifBlank { "Combo en promoción" }
    }
}

@Composable
fun PromosRadarTab(
    detectedPromos: List<DetectedPromo>,
    nearbyHuecaPromos: List<HuecaWithDistance>,
    userLocation: GeoPoint? = null,
    isOnline: Boolean = true,
    isListenerPermissionGranted: Boolean,
    onRetryConnection: () -> Unit = {},
    onOpenListenerSettings: () -> Unit,
    onDismissDetectedPromo: (String) -> Unit,
    onClearAllDetectedPromos: () -> Unit,
    onOpenHuecaDetails: (HuecaWithDistance) -> Unit
) {
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf(PromoRadarFilter.ALL) }
    var activeOrderTarget by remember { mutableStateOf<OrderPickerTarget?>(null) }

    val filteredDetected = remember(detectedPromos, selectedFilter) {
        when (selectedFilter) {
            PromoRadarFilter.ALL -> detectedPromos
            PromoRadarFilter.DELIVERY -> detectedPromos.filter { it.category == PromoSourceCategory.DELIVERY }
            PromoRadarFilter.STORES -> detectedPromos.filter { it.category == PromoSourceCategory.STORE }
            PromoRadarFilter.NEARBY_HUECAS -> emptyList()
        }
    }

    val filteredHuecas = remember(nearbyHuecaPromos, selectedFilter) {
        when (selectedFilter) {
            PromoRadarFilter.ALL, PromoRadarFilter.NEARBY_HUECAS -> nearbyHuecaPromos
            PromoRadarFilter.DELIVERY, PromoRadarFilter.STORES -> emptyList()
        }
    }

    val totalVisiblePromos = filteredDetected.size + filteredHuecas.size

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
            .testTag("promos_radar_list"),
        contentPadding = PaddingValues(top = 10.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Promociones disponibles",
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Text(
                        text = "Elige si vas directo a la tienda o pides por app",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (isOnline && !isListenerPermissionGranted) {
                    Spacer(modifier = Modifier.width(8.dp))
                    OutlinedButton(
                        onClick = onOpenListenerSettings,
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier
                            .height(48.dp)
                            .testTag("enable_promo_listener_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = "Activar captura de promos",
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Activar", style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }

        if (!isOnline) {
            item {
                OfflineRadarGateCard(onRetryConnection = onRetryConnection)
            }
        } else {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PromoRadarFilter.entries.forEach { filter ->
                            FilterChip(
                                selected = selectedFilter == filter,
                                onClick = { selectedFilter = filter },
                                label = { Text(filter.label) },
                                modifier = Modifier.testTag("promo_filter_${filter.name}")
                            )
                        }
                    }
                    if (detectedPromos.isNotEmpty()) {
                        TextButton(
                            onClick = onClearAllDetectedPromos,
                            modifier = Modifier.testTag("clear_detected_promos_button")
                        ) {
                            Icon(
                                imageVector = Icons.Filled.DeleteSweep,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Limpiar")
                        }
                    }
                }
            }

            if (totalVisiblePromos == 0) {
                item {
                    EmptyPromosCard(
                        isPermissionGranted = isListenerPermissionGranted,
                        onOpenSettings = onOpenListenerSettings
                    )
                }
            } else {
                if (filteredHuecas.isNotEmpty()) {
                    items(filteredHuecas, key = { "hueca_promo_${it.hueca.id}" }) { item ->
                        NearbyHuecaPromoCard(
                            item = item,
                            onOpenDetails = { onOpenHuecaDetails(item) },
                            onGoDirectToStore = {
                                if (!NetworkMonitor.isOnline(context)) {
                                    android.widget.Toast.makeText(
                                        context,
                                        "Conéctate a internet para continuar",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    NavigationIntents.openGoogleMaps(
                                        context = context,
                                        latitude = item.hueca.latitude,
                                        longitude = item.hueca.longitude,
                                        label = item.hueca.name
                                    )
                                }
                            },
                            onOrderByApp = {
                                activeOrderTarget = OrderPickerTarget.HuecaPromo(item)
                            }
                        )
                    }
                }

                if (filteredDetected.isNotEmpty()) {
                    items(filteredDetected, key = { it.id }) { promo ->
                        DetectedPromoCard(
                            promo = promo,
                            onGoDirectToStore = {
                                if (!NetworkMonitor.isOnline(context)) {
                                    android.widget.Toast.makeText(
                                        context,
                                        "Conéctate a internet para continuar",
                                        android.widget.Toast.LENGTH_SHORT
                                    ).show()
                                } else {
                                    val storeQuery = RecognizedPromoApps.extractStoreQuery(promo)
                                    NavigationIntents.openNearbyStoreInMaps(
                                        context = context,
                                        storeQuery = storeQuery,
                                        userLocation = userLocation
                                    )
                                }
                            },
                            onOrderByApp = {
                                activeOrderTarget = OrderPickerTarget.External(promo)
                            },
                            onDismiss = { onDismissDetectedPromo(promo.id) }
                        )
                    }
                }
            }
        }
    }

    if (isOnline) {
        activeOrderTarget?.let { target ->
            OrderOptionsBottomSheet(
                target = target,
                userLocation = userLocation,
                onGoDirectToStore = {
                    when (target) {
                        is OrderPickerTarget.HuecaPromo -> {
                            NavigationIntents.openGoogleMaps(
                                context = context,
                                latitude = target.item.hueca.latitude,
                                longitude = target.item.hueca.longitude,
                                label = target.item.hueca.name
                            )
                        }
                        is OrderPickerTarget.External -> {
                            val storeQuery = RecognizedPromoApps.extractStoreQuery(target.promo)
                            NavigationIntents.openNearbyStoreInMaps(
                                context = context,
                                storeQuery = storeQuery,
                                userLocation = userLocation
                            )
                        }
                    }
                    activeOrderTarget = null
                },
                onDismiss = { activeOrderTarget = null }
            )
        }
    }
}

@Composable
private fun OfflineRadarGateCard(
    onRetryConnection: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("promos_offline_gate")
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.WifiOff,
                    contentDescription = "Sin conexión a internet",
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = "Radar disponible solo con internet",
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Text(
                text = "Conéctate a Wi-Fi o datos móviles para ver promociones disponibles, recibir alertas push y elegir si compras directo en tienda o pides por app.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Button(
                onClick = onRetryConnection,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("promos_retry_connection_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Reintentar conexión")
            }
        }
    }
}

@Composable
private fun EmptyPromosCard(
    isPermissionGranted: Boolean,
    onOpenSettings: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("empty_promos_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Filled.LocalOffer,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "No hay promociones activas en este filtro",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
            }
            Text(
                text = if (isPermissionGranted) {
                    "Apenas aparezca un combo cercano o llegue una promoción de tus apps de tiendas o delivery, la verás aquí."
                } else {
                    "Activa el radar de notificaciones para capturar automáticamente promociones y cupones de tus apps."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!isPermissionGranted) {
                Button(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                ) {
                    Text("Activar radar de promociones")
                }
            }
        }
    }
}

@Composable
private fun DetectedPromoCard(
    promo: DetectedPromo,
    onGoDirectToStore: () -> Unit,
    onOrderByApp: () -> Unit,
    onDismiss: () -> Unit
) {
    val relativeTime = remember(promo.detectedAtMillis) {
        if (promo.detectedAtMillis <= 0L) {
            "Reciente"
        } else {
            DateUtils.getRelativeTimeSpanString(
                promo.detectedAtMillis,
                System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS
            ).toString()
        }
    }

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("detected_promo_card_${promo.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.primary
                ) {
                    Text(
                        text = promo.discountBadge,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (promo.category == PromoSourceCategory.DELIVERY) {
                                Icons.Filled.DeliveryDining
                            } else {
                                Icons.Filled.Storefront
                            },
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = promo.sourceAppName,
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = relativeTime,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = "Descartar promo",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = promo.title,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (promo.body.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = promo.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }

            promo.promoCode?.trim()?.takeIf { it.isNotEmpty() }?.let { code ->
                Spacer(modifier = Modifier.height(8.dp))
                PromoCodeInfoPill(
                    code = code,
                    labelPrefix = "Código:",
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("detected_promo_code_${promo.id}")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            PromoDecisionActionRow(
                primaryAppLabel = if (promo.category == PromoSourceCategory.STORE) {
                    "App o Delivery"
                } else {
                    "Pedir por app"
                },
                storeButtonTag = "promo_go_store_${promo.id}",
                orderAppButtonTag = "promo_order_app_${promo.id}",
                onGoDirectToStore = onGoDirectToStore,
                onOrderByApp = onOrderByApp
            )
        }
    }
}

@Composable
private fun NearbyHuecaPromoCard(
    item: HuecaWithDistance,
    onOpenDetails: () -> Unit,
    onGoDirectToStore: () -> Unit,
    onOrderByApp: () -> Unit
) {
    val hueca = item.hueca
    Surface(
        onClick = onOpenDetails,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("nearby_hueca_promo_card_${hueca.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondary
                ) {
                    Text(
                        text = hueca.promoBadgeText,
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = hueca.name,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = hueca.promoTitle.ifBlank { "Combo con descuento" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${GeoUtils.formatDistance(item.distanceKm)} • ${hueca.neighborhood}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Ver detalle del local",
                    tint = MaterialTheme.colorScheme.secondary
                )
            }

            hueca.cleanPromoCode?.let { code ->
                Spacer(modifier = Modifier.height(8.dp))
                PromoCodeInfoPill(
                    code = code,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("nearby_hueca_promo_code_${hueca.id}")
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            PromoDecisionActionRow(
                primaryAppLabel = "Pedir por app",
                storeButtonTag = "promo_go_store_hueca_${hueca.id}",
                orderAppButtonTag = "promo_order_app_hueca_${hueca.id}",
                onGoDirectToStore = onGoDirectToStore,
                onOrderByApp = onOrderByApp
            )
        }
    }
}

@Composable
private fun PromoDecisionActionRow(
    primaryAppLabel: String,
    storeButtonTag: String,
    orderAppButtonTag: String,
    onGoDirectToStore: () -> Unit,
    onOrderByApp: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        OutlinedButton(
            onClick = onGoDirectToStore,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag(storeButtonTag)
        ) {
            Icon(
                imageVector = Icons.Filled.Storefront,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "Ir a tienda",
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Button(
            onClick = onOrderByApp,
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = MaterialTheme.colorScheme.secondary,
                contentColor = MaterialTheme.colorScheme.onSecondary
            ),
            modifier = Modifier
                .weight(1f)
                .height(48.dp)
                .testTag(orderAppButtonTag)
        ) {
            Icon(
                imageVector = Icons.Filled.DeliveryDining,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = primaryAppLabel,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OrderOptionsBottomSheet(
    target: OrderPickerTarget,
    userLocation: GeoPoint?,
    onGoDirectToStore: () -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val options = remember(target, context) {
        when (target) {
            is OrderPickerTarget.External -> RecognizedPromoApps.buildOrderOptionsForPromo(
                context = context,
                sourcePackage = target.promo.sourcePackage,
                sourceAppName = target.promo.sourceAppName,
                sourceCategory = target.promo.category,
                promoText = "${target.promo.title} ${target.promo.body}"
            )
            is OrderPickerTarget.HuecaPromo -> RecognizedPromoApps.buildOrderOptionsForPromo(
                context = context,
                sourceAppName = target.item.hueca.name,
                promoText = "${target.item.hueca.name} ${target.item.hueca.promoTitle}"
            )
        }
    }

    val storeOptions = options.filter { it.category == PromoSourceCategory.STORE }
    val deliveryOptions = options.filter { it.category == PromoSourceCategory.DELIVERY }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("order_options_sheet"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "¿Cómo quieres aprovechar esta promo?",
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = "${target.headerTitle} — ${target.subtitle}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            target.promoCode?.let { code ->
                PromoCodeInfoPill(
                    code = code,
                    labelPrefix = "Toca para copiar código:",
                    modifier = Modifier.fillMaxWidth()
                )
            }

            OutlinedButton(
                onClick = onGoDirectToStore,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("sheet_go_direct_store_button")
            ) {
                Icon(Icons.Filled.Directions, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (userLocation != null) "Ir directo a la tienda en Maps" else "Buscar tienda en Maps",
                    fontWeight = FontWeight.Bold
                )
            }

            if (storeOptions.isNotEmpty()) {
                Text(
                    text = "App de la tienda",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                storeOptions.forEach { option ->
                    OrderOptionRow(
                        option = option,
                        onClick = {
                            RecognizedPromoApps.launchOrderAppOption(context, option)
                            onDismiss()
                        }
                    )
                }
            }

            Text(
                text = "Apps de pedidos a domicilio",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )
            deliveryOptions.forEach { option ->
                OrderOptionRow(
                    option = option,
                    onClick = {
                        RecognizedPromoApps.launchOrderAppOption(context, option)
                        onDismiss()
                    }
                )
            }
        }
    }
}

@Composable
private fun OrderOptionRow(
    option: RecognizedPromoApps.OrderAppOption,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (option.isSourceApp) {
            MaterialTheme.colorScheme.secondaryContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
        },
        border = BorderStroke(
            1.dp,
            if (option.isSourceApp) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.outlineVariant
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("order_option_${option.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = if (option.category == PromoSourceCategory.STORE) {
                    Icons.Filled.Storefront
                } else {
                    Icons.Filled.DeliveryDining
                },
                contentDescription = null,
                tint = if (option.isSourceApp) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = option.displayName,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = when {
                        option.isInstalled && option.isSourceApp -> "Instalada • Origen de la promo"
                        option.isInstalled -> "Instalada en tu teléfono"
                        else -> "Abrir en Google Play"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = "Abrir ${option.displayName}",
                tint = MaterialTheme.colorScheme.primary
            )
        }
    }
}
