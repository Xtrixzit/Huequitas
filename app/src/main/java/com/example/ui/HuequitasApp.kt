package com.example.ui

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteForever
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.NearMe
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.NearMe
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.auth.AuthHelper
import com.example.data.HuequitasRepository
import com.example.promo.DeliveryPromoListenerService
import com.example.promo.DetectedPromoStore
import com.example.util.GeoUtils
import com.example.util.PromoNotificationHelper
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class HuequitasTab(val label: String) {
    MAPA("Mapa"),
    CERCANAS("Cercanas"),
    PROMOS("Promos"),
    GUARDADAS("Guardadas")
}

@Composable
fun AppContent(
    initialHuecaId: String? = null,
    initialOpenPromosTab: Boolean = false,
    onConsumeInitialHuecaId: () -> Unit = {},
    onConsumeOpenPromosTab: () -> Unit = {}
) {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose {
            Firebase.auth.removeAuthStateListener(listener)
        }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(
            onAuthSuccess = {
                currentUser = Firebase.auth.currentUser
            }
        )
    } else {
        val uid = user.uid
        key(uid) {
            val viewModel: HuequitasViewModel = viewModel(
                key = uid,
                factory = viewModelFactory {
                    initializer {
                        val app = checkNotNull(this[APPLICATION_KEY]) {
                            "APPLICATION_KEY missing from CreationExtras"
                        }
                        val dbId = app.getString(R.string.firestore_database_id)
                        val db = FirebaseFirestore.getInstance(dbId)
                        HuequitasViewModel(HuequitasRepository(db), uid)
                    }
                }
            )
            HuequitasMainScreen(
                viewModel = viewModel,
                userDisplayName = user.displayName ?: user.email?.substringBefore("@") ?: "Foodie",
                userEmail = user.email ?: "",
                initialHuecaId = initialHuecaId,
                initialOpenPromosTab = initialOpenPromosTab,
                onConsumeInitialHuecaId = onConsumeInitialHuecaId,
                onConsumeOpenPromosTab = onConsumeOpenPromosTab
            )
        }
    }
}

@SuppressLint("MissingPermission")
private fun fetchDeviceLocation(
    context: Context,
    onLocation: (Double, Double) -> Unit
) {
    val hasFine = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_FINE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    val hasCoarse = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED
    if (!hasFine && !hasCoarse) return

    val fusedClient = LocationServices.getFusedLocationProviderClient(context)
    fusedClient.lastLocation.addOnSuccessListener { loc ->
        if (loc != null) {
            onLocation(loc.latitude, loc.longitude)
        } else {
            fusedClient.getCurrentLocation(Priority.PRIORITY_BALANCED_POWER_ACCURACY, null)
                .addOnSuccessListener { fresh ->
                    if (fresh != null) {
                        onLocation(fresh.latitude, fresh.longitude)
                    }
                }
        }
    }
}

@Composable
fun HuequitasMainScreen(
    viewModel: HuequitasViewModel,
    userDisplayName: String,
    userEmail: String,
    initialHuecaId: String? = null,
    initialOpenPromosTab: Boolean = false,
    onConsumeInitialHuecaId: () -> Unit = {},
    onConsumeOpenPromosTab: () -> Unit = {}
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val huecasState by viewModel.huecasUiState.collectAsStateWithLifecycle()
    val nearbyPromos by viewModel.nearbyPromos.collectAsStateWithLifecycle()
    val detectedExternalPromos by DetectedPromoStore.promos.collectAsStateWithLifecycle()
    val filters by viewModel.filters.collectAsStateWithLifecycle()
    val userLocation by viewModel.userLocation.collectAsStateWithLifecycle()
    val selectedHuecaId by viewModel.selectedHuecaId.collectAsStateWithLifecycle()
    val reviewsState by viewModel.selectedHuecaReviews.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()
    val feedbackMessage by viewModel.feedbackMessage.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(HuequitasTab.MAPA) }
    var showFiltersSheet by remember { mutableStateOf(false) }
    var showAddHuecaSheet by remember { mutableStateOf(false) }
    var detailHuecaId by remember { mutableStateOf<String?>(null) }
    var dismissedPromoBannerId by remember { mutableStateOf<String?>(null) }

    var isListenerPermissionGranted by remember {
        mutableStateOf(DeliveryPromoListenerService.isPermissionGranted(context))
    }

    var hasLocationPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.ACCESS_COARSE_LOCATION
            ) == PackageManager.PERMISSION_GRANTED ||
                ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.ACCESS_FINE_LOCATION
                ) == PackageManager.PERMISSION_GRANTED
        )
    }

    var hasNotificationPermission by remember {
        mutableStateOf(PromoNotificationHelper.hasNotificationPermission(context))
    }
    var promoAlertsEnabled by remember {
        mutableStateOf(PromoNotificationHelper.isAlertsEnabled(context))
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(Unit) {
        DetectedPromoStore.loadIfNeeded(context)
        DeliveryPromoListenerService.ensureServiceBound(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isListenerPermissionGranted = DeliveryPromoListenerService.isPermissionGranted(context)
                if (isListenerPermissionGranted) {
                    DeliveryPromoListenerService.ensureServiceBound(context)
                }
                hasNotificationPermission = PromoNotificationHelper.hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotificationPermission = granted
        if (granted) {
            promoAlertsEnabled = true
            PromoNotificationHelper.setAlertsEnabled(context, true)
            PromoNotificationHelper.notifyNearbyPromosIfNeeded(context, nearbyPromos)
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        val granted = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        hasLocationPermission = granted
        if (granted) {
            fetchDeviceLocation(context) { lat, lng ->
                viewModel.updateUserLocation(lat, lng)
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        if (hasLocationPermission) {
            fetchDeviceLocation(context) { lat, lng ->
                viewModel.updateUserLocation(lat, lng)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_COARSE_LOCATION,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            )
        }
    }

    LaunchedEffect(nearbyPromos, promoAlertsEnabled, hasNotificationPermission) {
        if (promoAlertsEnabled && hasNotificationPermission) {
            PromoNotificationHelper.notifyNearbyPromosIfNeeded(context, nearbyPromos)
        }
    }

    LaunchedEffect(initialHuecaId) {
        if (!initialHuecaId.isNullOrBlank()) {
            viewModel.selectHueca(initialHuecaId)
            detailHuecaId = initialHuecaId
            onConsumeInitialHuecaId()
        }
    }

    LaunchedEffect(initialOpenPromosTab) {
        if (initialOpenPromosTab) {
            currentTab = HuequitasTab.PROMOS
            onConsumeOpenPromosTab()
        }
    }

    LaunchedEffect(feedbackMessage) {
        val msg = feedbackMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.consumeFeedback()
        }
    }

    val allItems = (huecasState as? UiState.Success)?.data ?: emptyList()
    val selectedPreviewItem = allItems.firstOrNull { it.hueca.id == selectedHuecaId }
    val detailItem = allItems.firstOrNull { it.hueca.id == detailHuecaId }
    val topNearbyPromo = nearbyPromos.firstOrNull { it.hueca.id != dismissedPromoBannerId }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 700.dp

        Row(modifier = Modifier.fillMaxSize()) {
            if (useRail) {
                NavigationRail(
                    containerColor = MaterialTheme.colorScheme.surface,
                    modifier = Modifier.fillMaxHeight()
                ) {
                    Spacer(modifier = Modifier.height(16.dp))
                    val totalPromosBadge = detectedExternalPromos.size + nearbyPromos.size
                    HuequitasTab.entries.forEach { tab ->
                        val selected = currentTab == tab
                        NavigationRailItem(
                            selected = selected,
                            onClick = { currentTab = tab },
                            icon = {
                                TabIcon(
                                    tab = tab,
                                    selected = selected,
                                    promoBadgeCount = if (tab == HuequitasTab.PROMOS) totalPromosBadge else 0
                                )
                            },
                            label = { Text(tab.label) },
                            modifier = Modifier.testTag("nav_rail_${tab.name}")
                        )
                    }
                }
            }

            Scaffold(
                modifier = Modifier.weight(1f),
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.navigationBars,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                floatingActionButton = {
                    if (currentTab != HuequitasTab.PROMOS) {
                        ExtendedFloatingActionButton(
                            onClick = { showAddHuecaSheet = true },
                            icon = {
                                Icon(Icons.Filled.AddLocationAlt, contentDescription = null)
                            },
                            text = {
                                Text(
                                    text = "Nueva huequita",
                                    style = MaterialTheme.typography.labelLarge
                                )
                            },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_add_hueca")
                        )
                    }
                },
                bottomBar = {
                    if (!useRail) {
                        val totalPromosBadge = detectedExternalPromos.size + nearbyPromos.size
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            tonalElevation = 4.dp
                        ) {
                            HuequitasTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        TabIcon(
                                            tab = tab,
                                            selected = selected,
                                            promoBadgeCount = if (tab == HuequitasTab.PROMOS) totalPromosBadge else 0
                                        )
                                    },
                                    label = { Text(tab.label) },
                                    modifier = Modifier.testTag("nav_bar_${tab.name}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    when (currentTab) {
                        HuequitasTab.MAPA -> {
                            MapExplorerTab(
                                huecasState = huecasState,
                                filters = filters,
                                userLocation = userLocation,
                                selectedPreviewItem = selectedPreviewItem,
                                topNearbyPromo = topNearbyPromo,
                                externalPromoCount = detectedExternalPromos.size,
                                isListenerPermissionGranted = isListenerPermissionGranted,
                                onSearchChange = viewModel::updateSearchQuery,
                                onToggleCuisine = viewModel::toggleCuisine,
                                onTogglePrice = viewModel::togglePrice,
                                onToggle24h = viewModel::setOnlyOpen24h,
                                onTogglePromo = viewModel::setOnlyWithPromo,
                                onOpenFullFilters = { showFiltersSheet = true },
                                onSelectHueca = { item ->
                                    viewModel.selectHueca(item.hueca.id)
                                },
                                onDismissPreview = { viewModel.selectHueca(null) },
                                onDismissPromoBanner = { promoId -> dismissedPromoBannerId = promoId },
                                onOpenPromosRadar = { currentTab = HuequitasTab.PROMOS },
                                onOpenDetails = { item ->
                                    viewModel.selectHueca(item.hueca.id)
                                    detailHuecaId = item.hueca.id
                                },
                                onToggleFavorite = { item ->
                                    viewModel.toggleFavorite(item.hueca.id, item.isFavorite)
                                },
                                onRequestCenterGps = {
                                    if (hasLocationPermission) {
                                        fetchDeviceLocation(context) { lat, lng ->
                                            viewModel.updateUserLocation(lat, lng)
                                        }
                                    } else {
                                        locationPermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_COARSE_LOCATION,
                                                Manifest.permission.ACCESS_FINE_LOCATION
                                            )
                                        )
                                    }
                                },
                                onAddFirstHueca = { showAddHuecaSheet = true }
                            )
                        }

                        HuequitasTab.CERCANAS -> {
                            NearbyHuecasTab(
                                huecasState = huecasState,
                                filters = filters,
                                hasLocationPermission = hasLocationPermission,
                                topNearbyPromo = topNearbyPromo,
                                onRequestLocation = {
                                    locationPermissionLauncher.launch(
                                        arrayOf(
                                            Manifest.permission.ACCESS_COARSE_LOCATION,
                                            Manifest.permission.ACCESS_FINE_LOCATION
                                        )
                                    )
                                },
                                onSearchChange = viewModel::updateSearchQuery,
                                onToggleCuisine = viewModel::toggleCuisine,
                                onTogglePrice = viewModel::togglePrice,
                                onToggle24h = viewModel::setOnlyOpen24h,
                                onTogglePromo = viewModel::setOnlyWithPromo,
                                onOpenFullFilters = { showFiltersSheet = true },
                                onClearFilters = viewModel::clearFilters,
                                onDismissPromoBanner = { promoId -> dismissedPromoBannerId = promoId },
                                onOpenDetails = { item ->
                                    viewModel.selectHueca(item.hueca.id)
                                    detailHuecaId = item.hueca.id
                                },
                                onToggleFavorite = { item ->
                                    viewModel.toggleFavorite(item.hueca.id, item.isFavorite)
                                },
                                onAddFirstHueca = { showAddHuecaSheet = true }
                            )
                        }

                        HuequitasTab.PROMOS -> {
                            PromosRadarTab(
                                detectedPromos = detectedExternalPromos,
                                nearbyHuecaPromos = nearbyPromos,
                                isListenerPermissionGranted = isListenerPermissionGranted,
                                onOpenListenerSettings = {
                                    DeliveryPromoListenerService.openNotificationListenerSettings(context)
                                },
                                onDismissDetectedPromo = { promoId ->
                                    DetectedPromoStore.removePromo(context, promoId)
                                },
                                onClearAllDetectedPromos = {
                                    DetectedPromoStore.clearAll(context)
                                },
                                onOpenHuecaDetails = { item ->
                                    viewModel.selectHueca(item.hueca.id)
                                    detailHuecaId = item.hueca.id
                                }
                            )
                        }

                        HuequitasTab.GUARDADAS -> {
                            FavoritesAndProfileTab(
                                huecasState = huecasState,
                                userDisplayName = userDisplayName,
                                userEmail = userEmail,
                                promoAlertsEnabled = promoAlertsEnabled && hasNotificationPermission,
                                onTogglePromoAlerts = { enabled ->
                                    if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !hasNotificationPermission) {
                                        notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        promoAlertsEnabled = enabled
                                        PromoNotificationHelper.setAlertsEnabled(context, enabled)
                                        if (enabled) {
                                            PromoNotificationHelper.notifyNearbyPromosIfNeeded(context, nearbyPromos)
                                        }
                                    }
                                },
                                onOpenDetails = { item ->
                                    viewModel.selectHueca(item.hueca.id)
                                    detailHuecaId = item.hueca.id
                                },
                                onToggleFavorite = { item ->
                                    viewModel.toggleFavorite(item.hueca.id, item.isFavorite)
                                },
                                onSignOut = {
                                    AuthHelper.signOut(credentialManager, scope)
                                },
                                isDeletingAccount = isSubmitting,
                                onDeleteAccount = {
                                    viewModel.deleteUserAccountAndData(context) {
                                        AuthHelper.signOut(credentialManager, scope)
                                    }
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showFiltersSheet) {
        CustomFiltersSheet(
            filters = filters,
            onToggleCuisine = viewModel::toggleCuisine,
            onTogglePrice = viewModel::togglePrice,
            onSetMinRating = viewModel::setMinRating,
            onSetOnly24h = viewModel::setOnlyOpen24h,
            onSetOnlyPromo = viewModel::setOnlyWithPromo,
            onSetMaxDistance = viewModel::setMaxDistanceKm,
            onClearAll = viewModel::clearFilters,
            onDismiss = { showFiltersSheet = false }
        )
    }

    if (showAddHuecaSheet) {
        AddHuecaSheet(
            userLocation = userLocation,
            isSubmitting = isSubmitting,
            onRequestGpsLocation = {
                if (hasLocationPermission) {
                    fetchDeviceLocation(context) { lat, lng ->
                        viewModel.updateUserLocation(lat, lng)
                    }
                } else {
                    locationPermissionLauncher.launch(
                        arrayOf(
                            Manifest.permission.ACCESS_COARSE_LOCATION,
                            Manifest.permission.ACCESS_FINE_LOCATION
                        )
                    )
                }
            },
            onCreateHueca = { name, cuisine, price, neighborhood, address, desc, hours, open24h, promoActive, promoTitle, promoDiscount, googleLink, lat, lng, rating, review, photo ->
                viewModel.createHueca(
                    name = name,
                    cuisine = cuisine,
                    priceRange = price,
                    neighborhood = neighborhood,
                    address = address,
                    description = desc,
                    hoursText = hours,
                    open24h = open24h,
                    promoActive = promoActive,
                    promoTitle = promoTitle,
                    promoDiscountPercent = promoDiscount,
                    googleMapsLink = googleLink,
                    latitude = lat,
                    longitude = lng,
                    initialRating = rating,
                    initialReviewComment = review,
                    photoBase64 = photo,
                    onSuccess = { newId ->
                        showAddHuecaSheet = false
                        viewModel.selectHueca(newId)
                    }
                )
            },
            onDismiss = { showAddHuecaSheet = false }
        )
    }

    if (detailItem != null) {
        HuecaDetailSheet(
            item = detailItem,
            currentUserId = viewModel.currentUserId,
            reviewsState = reviewsState,
            isSubmitting = isSubmitting,
            onToggleFavorite = {
                viewModel.toggleFavorite(detailItem.hueca.id, detailItem.isFavorite)
            },
            onSubmitReview = { rating, comment, photo, _, onDone ->
                viewModel.addReview(detailItem.hueca.id, rating, comment, photo, onDone)
            },
            onUpdatePromo = { promoActive, promoTitle, discountPercent, onDone ->
                viewModel.updateHuecaPromo(
                    huecaId = detailItem.hueca.id,
                    promoActive = promoActive,
                    promoTitle = promoTitle,
                    promoDiscountPercent = discountPercent,
                    onSuccess = onDone
                )
            },
            onDeleteHueca = {
                val id = detailItem.hueca.id
                viewModel.deleteHueca(id) {
                    detailHuecaId = null
                    viewModel.selectHueca(null)
                }
            },
            onDeleteReview = { reviewId ->
                viewModel.deleteReview(detailItem.hueca.id, reviewId)
            },
            onDismiss = { detailHuecaId = null }
        )
    }
}

@Composable
private fun TabIcon(tab: HuequitasTab, selected: Boolean, promoBadgeCount: Int = 0) {
    val icon = when (tab) {
        HuequitasTab.MAPA -> if (selected) Icons.Filled.Explore else Icons.Outlined.Explore
        HuequitasTab.CERCANAS -> if (selected) Icons.Filled.NearMe else Icons.Outlined.NearMe
        HuequitasTab.PROMOS -> if (selected) Icons.Filled.LocalOffer else Icons.Outlined.LocalOffer
        HuequitasTab.GUARDADAS -> if (selected) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder
    }
    if (promoBadgeCount > 0) {
        BadgedBox(
            badge = {
                Badge {
                    Text(if (promoBadgeCount > 99) "99+" else promoBadgeCount.toString())
                }
            }
        ) {
            Icon(imageVector = icon, contentDescription = tab.label)
        }
    } else {
        Icon(imageVector = icon, contentDescription = tab.label)
    }
}

@Composable
private fun NearbyPromoAlertBanner(
    promoItem: HuecaWithDistance,
    onOpenPromo: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hueca = promoItem.hueca
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
        shadowElevation = 6.dp,
        modifier = modifier
            .fillMaxWidth()
            .clickable { onOpenPromo() }
            .testTag("nearby_promo_banner")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.secondary,
                shape = RoundedCornerShape(10.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocalOffer,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondary,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = hueca.promoBadgeText,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSecondary
                    )
                }
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Promo cerca en ${hueca.name} (${GeoUtils.formatDistance(promoItem.distanceKm)})",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = hueca.promoTitle.ifBlank { "Descuento en combo activo" },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.85f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = onDismiss, modifier = Modifier.size(36.dp)) {
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = "Cerrar aviso",
                    tint = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
        }
    }
}

@Composable
private fun MapExplorerTab(
    huecasState: UiState<List<HuecaWithDistance>>,
    filters: FilterState,
    userLocation: com.example.util.GeoPoint?,
    selectedPreviewItem: HuecaWithDistance?,
    topNearbyPromo: HuecaWithDistance?,
    externalPromoCount: Int,
    isListenerPermissionGranted: Boolean,
    onSearchChange: (String) -> Unit,
    onToggleCuisine: (com.example.data.CuisineType) -> Unit,
    onTogglePrice: (com.example.data.PriceRange) -> Unit,
    onToggle24h: (Boolean) -> Unit,
    onTogglePromo: (Boolean) -> Unit,
    onOpenFullFilters: () -> Unit,
    onSelectHueca: (HuecaWithDistance) -> Unit,
    onDismissPreview: () -> Unit,
    onDismissPromoBanner: (String) -> Unit,
    onOpenPromosRadar: () -> Unit,
    onOpenDetails: (HuecaWithDistance) -> Unit,
    onToggleFavorite: (HuecaWithDistance) -> Unit,
    onRequestCenterGps: () -> Unit,
    onAddFirstHueca: () -> Unit
) {
    val huecas = (huecasState as? UiState.Success)?.data ?: emptyList()

    Box(modifier = Modifier.fillMaxSize()) {
        InteractiveHuecasMap(
            huecas = huecas,
            selectedHuecaId = selectedPreviewItem?.hueca?.id,
            userLocation = userLocation,
            onSelectHueca = onSelectHueca,
            onRequestCenterLocation = onRequestCenterGps
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            UrbanSearchAndFilterBar(
                filters = filters,
                onSearchChange = onSearchChange,
                onToggleCuisine = onToggleCuisine,
                onTogglePrice = onTogglePrice,
                onToggle24h = onToggle24h,
                onTogglePromo = onTogglePromo,
                onOpenFullFilters = onOpenFullFilters
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                ) {
                    Text(
                        text = when (huecasState) {
                            is UiState.Loading -> "Cargando huequitas..."
                            is UiState.Error -> huecasState.message
                            is UiState.Success -> "${huecas.size} huequitas en el mapa"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    )
                }

                Surface(
                    onClick = onOpenPromosRadar,
                    color = if (isListenerPermissionGranted) {
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.94f)
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.94f)
                    },
                    shape = CircleShape,
                    border = BorderStroke(
                        1.dp,
                        if (isListenerPermissionGranted) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
                    ),
                    modifier = Modifier.testTag("map_radar_promos_pill")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalOffer,
                            contentDescription = null,
                            tint = if (isListenerPermissionGranted) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            },
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = when {
                                externalPromoCount > 0 -> "$externalPromoCount promos apps"
                                isListenerPermissionGranted -> "Radar delivery activo"
                                else -> "Radar delivery"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = if (isListenerPermissionGranted) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSecondaryContainer
                            }
                        )
                    }
                }
            }

            if (topNearbyPromo != null && selectedPreviewItem == null) {
                Spacer(modifier = Modifier.height(8.dp))
                NearbyPromoAlertBanner(
                    promoItem = topNearbyPromo,
                    onOpenPromo = { onOpenDetails(topNearbyPromo) },
                    onDismiss = { onDismissPromoBanner(topNearbyPromo.hueca.id) }
                )
            }
        }

        if (huecasState is UiState.Success && huecas.isEmpty() && filters.activeFilterCount == 0 && filters.searchQuery.isBlank()) {
            Surface(
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.95f),
                shape = RoundedCornerShape(20.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                shadowElevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 86.dp)
                    .widthIn(max = 460.dp)
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_empty_huecas),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(RoundedCornerShape(14.dp))
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Aún no hay huequitas aquí",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = "¡Estrena el mapa registrando tu rincón favorito!",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = onAddFirstHueca) {
                        Text("Agregar")
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = selectedPreviewItem != null,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = 14.dp)
                .padding(bottom = 84.dp)
                .widthIn(max = 560.dp)
        ) {
            selectedPreviewItem?.let { item ->
                HuecaMapPreviewCard(
                    item = item,
                    onDismiss = onDismissPreview,
                    onOpenDetails = { onOpenDetails(item) },
                    onToggleFavorite = { onToggleFavorite(item) }
                )
            }
        }
    }
}

@Composable
private fun NearbyHuecasTab(
    huecasState: UiState<List<HuecaWithDistance>>,
    filters: FilterState,
    hasLocationPermission: Boolean,
    topNearbyPromo: HuecaWithDistance?,
    onRequestLocation: () -> Unit,
    onSearchChange: (String) -> Unit,
    onToggleCuisine: (com.example.data.CuisineType) -> Unit,
    onTogglePrice: (com.example.data.PriceRange) -> Unit,
    onToggle24h: (Boolean) -> Unit,
    onTogglePromo: (Boolean) -> Unit,
    onOpenFullFilters: () -> Unit,
    onClearFilters: () -> Unit,
    onDismissPromoBanner: (String) -> Unit,
    onOpenDetails: (HuecaWithDistance) -> Unit,
    onToggleFavorite: (HuecaWithDistance) -> Unit,
    onAddFirstHueca: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))
        Text(
            text = "Huecas cercanas",
            style = MaterialTheme.typography.headlineMedium
        )
        Text(
            text = "Ordenadas por distancia para comer rico a cualquier hora",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (!hasLocationPermission) {
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                color = MaterialTheme.colorScheme.secondaryContainer,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Filled.MyLocation,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Activa tu ubicación para calcular distancias exactas.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = onRequestLocation) {
                        Text("Activar")
                    }
                }
            }
        }

        if (topNearbyPromo != null) {
            Spacer(modifier = Modifier.height(10.dp))
            NearbyPromoAlertBanner(
                promoItem = topNearbyPromo,
                onOpenPromo = { onOpenDetails(topNearbyPromo) },
                onDismiss = { onDismissPromoBanner(topNearbyPromo.hueca.id) }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        UrbanSearchAndFilterBar(
            filters = filters,
            onSearchChange = onSearchChange,
            onToggleCuisine = onToggleCuisine,
            onTogglePrice = onTogglePrice,
            onToggle24h = onToggle24h,
            onTogglePromo = onTogglePromo,
            onOpenFullFilters = onOpenFullFilters
        )
        Spacer(modifier = Modifier.height(10.dp))

        when (huecasState) {
            is UiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is UiState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = huecasState.message,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center
                    )
                }
            }
            is UiState.Success -> {
                if (huecasState.data.isEmpty()) {
                    EmptyHuecasState(
                        hasActiveFilters = filters.activeFilterCount > 0 || filters.searchQuery.isNotBlank(),
                        onClearFilters = onClearFilters,
                        onAddHueca = onAddFirstHueca
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(huecasState.data, key = { it.hueca.id }) { item ->
                            HuecaListCard(
                                item = item,
                                onClick = { onOpenDetails(item) },
                                onToggleFavorite = { onToggleFavorite(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FavoritesAndProfileTab(
    huecasState: UiState<List<HuecaWithDistance>>,
    userDisplayName: String,
    userEmail: String,
    promoAlertsEnabled: Boolean,
    isDeletingAccount: Boolean,
    onTogglePromoAlerts: (Boolean) -> Unit,
    onOpenDetails: (HuecaWithDistance) -> Unit,
    onToggleFavorite: (HuecaWithDistance) -> Unit,
    onSignOut: () -> Unit,
    onDeleteAccount: () -> Unit
) {
    val favorites = (huecasState as? UiState.Success)?.data?.filter { it.isFavorite } ?: emptyList()
    var showDeleteAccountDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 16.dp)
    ) {
        Spacer(modifier = Modifier.height(10.dp))

        Surface(
            shape = RoundedCornerShape(20.dp),
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = userDisplayName.firstOrNull()?.uppercase() ?: "H",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = userDisplayName,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        if (userEmail.isNotBlank()) {
                            Text(
                                text = userEmail,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = onSignOut,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("sign_out_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.Logout,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Salir")
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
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
                            imageVector = Icons.Filled.NotificationsActive,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Column {
                            Text(
                                text = "Notificar combos cercanos",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "Avisos cuando haya descuentos a menos de 5 km",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = promoAlertsEnabled,
                        onCheckedChange = onTogglePromoAlerts,
                        modifier = Modifier.testTag("switch_promo_alerts")
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(
                        onClick = { showDeleteAccountDialog = true },
                        enabled = !isDeletingAccount,
                        colors = ButtonDefaults.textButtonColors(
                            contentColor = MaterialTheme.colorScheme.error
                        ),
                        modifier = Modifier.testTag("delete_account_button")
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteForever,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Eliminar cuenta y datos")
                    }
                }
            }
        }

        if (showDeleteAccountDialog) {
            AlertDialog(
                onDismissRequest = { if (!isDeletingAccount) showDeleteAccountDialog = false },
                title = { Text("¿Eliminar cuenta y datos?") },
                text = {
                    Text(
                        "Esta acción eliminará de forma permanente tu cuenta vinculada de Google en Huequitas, tu lista de huecas guardadas y el historial local de promos detectadas."
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            showDeleteAccountDialog = false
                            onDeleteAccount()
                        },
                        enabled = !isDeletingAccount,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.testTag("confirm_delete_account_button")
                    ) {
                        Text("Eliminar definitivamente")
                    }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showDeleteAccountDialog = false },
                        enabled = !isDeletingAccount
                    ) {
                        Text("Cancelar")
                    }
                }
            )
        }

        Spacer(modifier = Modifier.height(18.dp))
        Text(
            text = "Tus huecas guardadas (${favorites.size})",
            style = MaterialTheme.typography.headlineSmall
        )
        Spacer(modifier = Modifier.height(10.dp))

        if (favorites.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.widthIn(max = 320.dp)
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_empty_huecas),
                        contentDescription = "Sin guardadas aún",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(170.dp)
                            .clip(RoundedCornerShape(20.dp))
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Guarda tus huecas imperdibles",
                        style = MaterialTheme.typography.titleLarge,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Toca el corazón en cualquier restaurante del mapa o de Cercanas para tenerlo siempre a mano.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(favorites, key = { it.hueca.id }) { item ->
                    HuecaListCard(
                        item = item,
                        onClick = { onOpenDetails(item) },
                        onToggleFavorite = { onToggleFavorite(item) }
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyHuecasState(
    hasActiveFilters: Boolean,
    onClearFilters: () -> Unit,
    onAddHueca: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .widthIn(max = 340.dp)
                .padding(16.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_huecas),
                contentDescription = "Ilustración de búsqueda de huequitas",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(180.dp)
                    .clip(RoundedCornerShape(22.dp))
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = if (hasActiveFilters) {
                    "Ninguna hueca coincide con tus filtros"
                } else {
                    "¡Tu ciudad espera por sus huequitas!"
                },
                style = MaterialTheme.typography.titleLarge,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = if (hasActiveFilters) {
                    "Prueba quitando algún filtro de precio, cocina o distancia."
                } else {
                    "Registra ese puesto secreto o restaurante callejero con su foto y reseña."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = if (hasActiveFilters) onClearFilters else onAddHueca,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text(if (hasActiveFilters) "Limpiar filtros" else "Registrar primera hueca")
            }
        }
    }
}
