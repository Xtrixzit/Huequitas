package com.example.ui

import android.content.Context
import android.text.format.DateUtils
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.DeliveryDining
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.example.util.GeoUtils

private enum class PromoRadarFilter(val label: String) {
    ALL("Todas"),
    DELIVERY("Delivery"),
    STORES("Tiendas")
}

@Composable
fun PromosRadarTab(
    detectedPromos: List<DetectedPromo>,
    nearbyHuecaPromos: List<HuecaWithDistance>,
    isListenerPermissionGranted: Boolean,
    onOpenListenerSettings: () -> Unit,
    onDismissDetectedPromo: (String) -> Unit,
    onClearAllDetectedPromos: () -> Unit,
    onOpenHuecaDetails: (HuecaWithDistance) -> Unit
) {
    val context = LocalContext.current
    var selectedFilter by remember { mutableStateOf(PromoRadarFilter.ALL) }

    val filteredDetected = remember(detectedPromos, selectedFilter) {
        when (selectedFilter) {
            PromoRadarFilter.ALL -> detectedPromos
            PromoRadarFilter.DELIVERY -> detectedPromos.filter { it.category == PromoSourceCategory.DELIVERY }
            PromoRadarFilter.STORES -> detectedPromos.filter { it.category == PromoSourceCategory.STORE }
        }
    }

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
            Column {
                Text(
                    text = "Radar de Promos",
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "Detecta ofertas de apps de delivery, cadenas reconocidas y huequitas cerca de ti",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            DetectorStatusCard(
                isGranted = isListenerPermissionGranted,
                onOpenSettings = onOpenListenerSettings
            )
        }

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

        item {
            Text(
                text = "Detectadas de Delivery y Tiendas (${filteredDetected.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }

        if (filteredDetected.isEmpty()) {
            item {
                EmptyDetectedPromosCard(isPermissionGranted = isListenerPermissionGranted)
            }
        } else {
            items(filteredDetected, key = { it.id }) { promo ->
                DetectedPromoCard(
                    promo = promo,
                    onOpenSourceApp = { launchRecognizedApp(context, promo) },
                    onDismiss = { onDismissDetectedPromo(promo.id) }
                )
            }
        }

        item {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Combos en Huecas Cercanas (${nearbyHuecaPromos.size})",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
        }

        if (nearbyHuecaPromos.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalOffer,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = "No hay huecas a menos de 5 km con combos activos ahora mismo.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(nearbyHuecaPromos, key = { "hueca_promo_${it.hueca.id}" }) { item ->
                NearbyHuecaPromoCard(
                    item = item,
                    onOpenDetails = { onOpenHuecaDetails(item) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetectorStatusCard(
    isGranted: Boolean,
    onOpenSettings: () -> Unit
) {
    val monitoredBrands = remember {
        listOf(
            "Rappi", "Uber Eats", "PedidosYa", "DiDi Food",
            "McDonald's", "KFC", "Burger King", "Domino's",
            "Pizza Hut", "Starbucks", "Juan Valdez", "Subway"
        )
    }
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = if (isGranted) {
            MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.55f)
        } else {
            MaterialTheme.colorScheme.secondaryContainer
        },
        border = BorderStroke(
            1.dp,
            if (isGranted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(
                    shape = CircleShape,
                    color = if (isGranted) {
                        MaterialTheme.colorScheme.tertiary
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isGranted) {
                                Icons.Filled.NotificationsActive
                            } else {
                                Icons.Filled.NotificationsOff
                            },
                            contentDescription = null,
                            tint = if (isGranted) {
                                MaterialTheme.colorScheme.onTertiary
                            } else {
                                MaterialTheme.colorScheme.onSecondary
                            }
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = if (isGranted) {
                                "Detector de apps activo"
                            } else {
                                "Activa el detector de promos"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        if (isGranted) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Activo",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Text(
                        text = if (isGranted) {
                            "Escuchando ofertas de apps de delivery y cadenas reconocidas. Procesamiento 100 % local en tu dispositivo; nunca subimos tus notificaciones."
                        } else {
                            "Concede acceso a notificaciones para capturar descuentos y combos apenas lleguen. Procesamiento 100 % local en tu dispositivo; nunca enviamos tus notificaciones a servidores externos."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                monitoredBrands.forEach { brand ->
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Text(
                            text = brand,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            if (!isGranted) {
                Spacer(modifier = Modifier.height(12.dp))
                Button(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("enable_promo_listener_button")
                ) {
                    Text("Activar acceso a notificaciones en Ajustes")
                }
            } else {
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .height(48.dp)
                        .testTag("manage_promo_listener_button")
                ) {
                    Text("Administrar permiso en Ajustes")
                }
            }
        }
    }
}

@Composable
private fun EmptyDetectedPromosCard(isPermissionGranted: Boolean) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = if (isPermissionGranted) {
                    "Aún no han llegado promos nuevas"
                } else {
                    "Radar esperando autorización"
                },
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )
            Text(
                text = if (isPermissionGranted) {
                    "Cuando tus apps de delivery (Rappi, Uber Eats, PedidosYa, DiDi Food) o restaurantes (KFC, McDonald's, Burger King, Domino's, Starbucks) envíen un descuento, cupón o 2x1, aparecerá aquí automáticamente."
                } else {
                    "Activa el acceso a notificaciones arriba y elige Huequitas para detectar automáticamente promos reales de tus apps instaladas."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun DetectedPromoCard(
    promo: DetectedPromo,
    onOpenSourceApp: () -> Unit,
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
            Button(
                onClick = onOpenSourceApp,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("open_promo_app_${promo.sourcePackage}")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("Abrir ${promo.sourceAppName}")
            }
        }
    }
}

@Composable
private fun NearbyHuecaPromoCard(
    item: HuecaWithDistance,
    onOpenDetails: () -> Unit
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
        Row(
            modifier = Modifier.padding(14.dp),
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
                hueca.cleanPromoCode?.let { code ->
                    Spacer(modifier = Modifier.height(6.dp))
                    PromoCodeInfoPill(
                        code = code,
                        modifier = Modifier.testTag("nearby_hueca_promo_code_${hueca.id}")
                    )
                }
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                contentDescription = "Ver hueca",
                tint = MaterialTheme.colorScheme.secondary
            )
        }
    }
}

private fun launchRecognizedApp(context: Context, promo: DetectedPromo) {
    val launchIntent = context.packageManager.getLaunchIntentForPackage(promo.sourcePackage)
    if (launchIntent != null) {
        try {
            context.startActivity(launchIntent)
        } catch (_: Exception) {
            Toast.makeText(
                context,
                "No se pudo abrir ${promo.sourceAppName}",
                Toast.LENGTH_SHORT
            ).show()
        }
    } else {
        Toast.makeText(
            context,
            "${promo.sourceAppName} no está disponible en este dispositivo",
            Toast.LENGTH_SHORT
        ).show()
    }
}
