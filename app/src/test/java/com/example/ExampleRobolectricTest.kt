package com.example

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import com.example.data.CuisineType
import com.example.data.Hueca
import com.example.data.HuecaReview
import com.example.data.OperationType
import com.example.data.PriceRange
import com.example.data.handleFirestoreError
import com.example.promo.DetectedPromo
import com.example.promo.DetectedPromoStore
import com.example.promo.PromoSourceCategory
import com.example.promo.RecognizedPromoApps
import com.example.ui.AddHuecaSheet
import com.example.ui.AuthScreen
import com.example.ui.FilterState
import com.example.ui.ForceUpdateDialog
import com.example.ui.HuecaDetailSheet
import com.example.ui.HuecaWithDistance
import com.example.ui.InteractiveHuecasMap
import com.example.ui.MapLayerStyle
import com.example.ui.PromosRadarTab
import com.example.ui.UberNearbyPeekStrip
import com.example.ui.UberVectorMapConfig
import com.example.ui.UiState
import com.example.ui.formatUberEta
import com.example.ui.theme.HuequitasTheme
import com.example.update.AppUpdateInfo
import com.example.update.GitHubUpdateManager
import com.example.util.GeoPoint
import com.example.util.GeoUtils
import androidx.compose.runtime.mutableStateOf
import com.example.util.NavigationIntents
import com.example.util.NetworkMonitor
import com.example.util.PromoNotificationHelper
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowNetworkCapabilities

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `play store metadata and manifest compliance checks pass`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Huequitas", appName)
        assertEquals("Promos", context.getString(R.string.nav_promos))
        assertTrue("App name must be <= 30 chars for Google Play", appName.length <= 30)
        assertFalse("App name must not be ALL CAPS", appName == appName.uppercase())

        @Suppress("DEPRECATION")
        val pkgInfo = context.packageManager.getPackageInfo(
            context.packageName,
            PackageManager.GET_PERMISSIONS or PackageManager.GET_SERVICES or PackageManager.GET_ACTIVITIES
        )

        assertEquals(36, pkgInfo.applicationInfo?.targetSdkVersion)

        val requestedPermissions = pkgInfo.requestedPermissions?.toSet().orEmpty()
        val prohibitedPermissions = setOf(
            Manifest.permission.READ_EXTERNAL_STORAGE,
            Manifest.permission.WRITE_EXTERNAL_STORAGE,
            Manifest.permission.READ_MEDIA_IMAGES,
            Manifest.permission.READ_MEDIA_VIDEO,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION,
            "android.permission.QUERY_ALL_PACKAGES",
            "android.permission.REQUEST_INSTALL_PACKAGES",
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.READ_SMS
        )
        prohibitedPermissions.forEach { forbidden ->
            assertFalse(
                "Manifest must not request restricted/prohibited permission: $forbidden",
                forbidden in requestedPermissions
            )
        }

        val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
            setPackage(context.packageName)
        }
        @Suppress("DEPRECATION")
        val resolvedLaunchers = context.packageManager.queryIntentActivities(launcherIntent, 0)
        assertTrue("MainActivity must resolve as LAUNCHER activity", resolvedLaunchers.isNotEmpty())
        assertTrue(resolvedLaunchers.any { it.activityInfo.name.endsWith("MainActivity") })

        val listenerService = pkgInfo.services?.firstOrNull {
            it.name.endsWith("DeliveryPromoListenerService")
        }
        assertNotNull("DeliveryPromoListenerService must be declared", listenerService)
        assertEquals(
            Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE,
            listenerService?.permission
        )

        val syncJobService = pkgInfo.services?.firstOrNull {
            it.name.endsWith("NearbyPromoSyncJobService")
        }
        assertNotNull("NearbyPromoSyncJobService must be declared", syncJobService)
        assertEquals(
            "android.permission.BIND_JOB_SERVICE",
            syncJobService?.permission
        )
        assertTrue(
            "Manifest must declare ACCESS_NETWORK_STATE for online-only radar checks",
            Manifest.permission.ACCESS_NETWORK_STATE in requestedPermissions
        )
    }

    @Test
    fun `geo distance calculation and formatting work across locales`() {
        val samePoint = GeoUtils.haversineDistanceKm(-0.2050, -78.4850, -0.2050, -78.4850)
        assertEquals(0.0, samePoint, 0.001)
        assertEquals("10 m", GeoUtils.formatDistance(0.005))
        assertEquals("450 m", GeoUtils.formatDistance(0.45))
        assertEquals("2.5 km", GeoUtils.formatDistance(2.5))
    }

    @Test
    fun `filter state tracks active custom filters cleanly`() {
        val empty = FilterState()
        assertEquals(0, empty.activeFilterCount)

        val custom = FilterState(
            selectedCuisines = setOf(CuisineType.PARRILLA, CuisineType.NOCTURNA),
            selectedPrices = setOf(PriceRange.BUDGET),
            minRating = 4.0,
            onlyOpen24h = true,
            onlyWithPromo = true,
            maxDistanceKm = 3.0
        )
        assertEquals(6, custom.activeFilterCount)
    }

    @Test
    fun `github update manager parses version json and detects new commits`() {
        assertEquals("frankaerazo/huequitas", GitHubUpdateManager.normalizeRepoInput("https://github.com/frankaerazo/huequitas.git"))
        assertEquals(102, GitHubUpdateManager.extractVersionCodeFromTag("v1.2"))

        val parsed = GitHubUpdateManager.parseVersionJson(
            """
            {
              "versionCode": 4,
              "versionName": "1.4-abc1234",
              "commitSha": "abc1234567890",
              "mandatory": true,
              "apkUrl": "https://github.com/frankaerazo/huequitas/releases/latest/download/Huequitas.apk",
              "releaseNotes": "Mapa mejorado y promos"
            }
            """.trimIndent(),
            "frankaerazo/huequitas"
        )
        assertNotNull(parsed)
        assertTrue(GitHubUpdateManager.isUpdateAvailable(parsed!!, currentVersionCode = 1, currentCommitSha = ""))
        assertTrue(GitHubUpdateManager.isUpdateAvailable(parsed.copy(versionCode = 4), currentVersionCode = 4, currentCommitSha = "oldsha999"))
        assertFalse(GitHubUpdateManager.isUpdateAvailable(parsed.copy(versionCode = 4), currentVersionCode = 4, currentCommitSha = "abc1234567890"))
    }

    @Test
    fun `interactive map renders controls immediately without api key providers`() {
        val styleUrls = UberVectorMapConfig.styleUrls()
        assertEquals(listOf(MapLayerStyle.LIGHT), MapLayerStyle.entries)
        assertTrue(styleUrls.any { it.contains("tiles.openfreemap.org/styles/positron") })
        assertTrue(styleUrls.none {
            it.contains("styles/dark") || it.contains("World_Imagery") || it.contains("cartocdn") || it.contains("key=", ignoreCase = true)
        })
        assertTrue(UberVectorMapConfig.isClutterLayer("building"))
        assertTrue(UberVectorMapConfig.isClutterLayer("building-3d"))
        assertTrue(UberVectorMapConfig.isClutterLayer("housenumber"))
        assertTrue(UberVectorMapConfig.isClutterLayer("poi_label"))
        assertFalse(UberVectorMapConfig.isClutterLayer("road_primary"))

        composeRule.setContent {
            HuequitasTheme {
                InteractiveHuecasMap(
                    huecas = emptyList(),
                    selectedHuecaId = null,
                    userLocation = GeoUtils.DEFAULT_URBAN_CENTER
                )
            }
        }

        composeRule.onNodeWithTag("interactive_huecas_map").assertIsDisplayed()
        composeRule.onNodeWithTag("map_style_toggle").assertDoesNotExist()
        composeRule.onNodeWithTag("map_zoom_in").assertIsDisplayed()
        composeRule.onNodeWithTag("map_zoom_out").assertIsDisplayed()
        composeRule.onNodeWithTag("map_center_gps").assertIsDisplayed()
        composeRule.onNodeWithText("14x").assertIsDisplayed()

        composeRule.onNodeWithTag("map_zoom_in").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("15x").assertIsDisplayed()

        composeRule.onNodeWithTag("map_zoom_out").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("map_zoom_out").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("13x").assertIsDisplayed()
    }

    @Test
    fun `force update overlay displays mandatory prompt and action buttons`() {
        val sampleUpdate = AppUpdateInfo(
            versionCode = 5,
            versionName = "1.5-xyz9876",
            commitSha = "xyz9876",
            mandatory = true,
            apkUrl = "https://github.com/frankaerazo/huequitas/releases/latest/download/Huequitas.apk",
            releaseNotes = "Nuevo radar de promos y mapa HD",
            sourceLabel = "Git (frankaerazo/huequitas)"
        )

        composeRule.setContent {
            HuequitasTheme {
                ForceUpdateDialog(
                    update = sampleUpdate,
                    currentVersionName = "1.0",
                    isChecking = false,
                    onUpdateNow = {},
                    onRecheck = {}
                )
            }
        }

        composeRule.onNodeWithTag("force_update_overlay").assertIsDisplayed()
        composeRule.onNodeWithTag("force_update_download_button").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("force_update_recheck_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `recognized promo apps detects delivery and store discounts`() {
        val rappi = RecognizedPromoApps.resolveApp("com.grability.rappi")
        assertNotNull(rappi)
        assertEquals("Rappi", rappi?.displayName)
        assertEquals(PromoSourceCategory.DELIVERY, rappi?.category)

        val kfc = RecognizedPromoApps.resolveApp("com.kfc.latam")
        assertNotNull(kfc)
        assertEquals("KFC", kfc?.displayName)
        assertEquals(PromoSourceCategory.STORE, kfc?.category)

        assertTrue(RecognizedPromoApps.isPromoNotification("¡Combo 2x1 hoy!", "40% de descuento en hamburguesas"))
        assertEquals("-40%", RecognizedPromoApps.extractDiscountBadge("40% OFF en combos", "Solo hoy"))
        assertEquals("2x1", RecognizedPromoApps.extractDiscountBadge("Jueves 2x1", "Pide por la app"))

        assertEquals("HUECA20", RecognizedPromoApps.extractPromoCode("Combo nocturno", "Usa el código: HUECA20 hoy"))
        assertEquals("RAPPI40", RecognizedPromoApps.extractPromoCode("Cupón RAPPI40", "40% de descuento en locales"))
        assertEquals("BURGER-15", RecognizedPromoApps.extractPromoCode("Promo code BURGER-15", "Solo en app"))
        assertNull(RecognizedPromoApps.extractPromoCode("2x1 en combos hoy", "Válido en todo el local"))
    }

    @Test
    fun `detected promo store adds deduplicates removes and clears`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        DetectedPromoStore.clearAll(context)

        val now = System.currentTimeMillis()
        val first = DetectedPromo(
            id = "p1",
            sourcePackage = "com.grability.rappi",
            sourceAppName = "Rappi",
            category = PromoSourceCategory.DELIVERY,
            title = "30% OFF Combo",
            body = "En locales cercanos con código RAPPI30",
            discountBadge = "-30%",
            detectedAtMillis = now,
            promoCode = "RAPPI30"
        )
        val duplicate = first.copy(id = "p2", detectedAtMillis = now + 60_000L)
        val storePromo = DetectedPromo(
            id = "p3",
            sourcePackage = "com.kfc.latam",
            sourceAppName = "KFC",
            category = PromoSourceCategory.STORE,
            title = "2x1 Mega Box",
            body = "Solo hoy",
            discountBadge = "2x1",
            detectedAtMillis = now + 120_000L
        )

        DetectedPromoStore.addOrUpdate(context, first)
        DetectedPromoStore.addOrUpdate(context, duplicate)
        DetectedPromoStore.addOrUpdate(context, storePromo)

        val listAfterAdd = DetectedPromoStore.promos.value
        assertEquals(2, listAfterAdd.size)
        assertEquals("p3", listAfterAdd[0].id)
        assertEquals("p2", listAfterAdd[1].id)
        assertEquals("RAPPI30", listAfterAdd[1].promoCode)

        DetectedPromoStore.removePromo(context, "p2")
        assertEquals(1, DetectedPromoStore.promos.value.size)

        DetectedPromoStore.clearAll(context)
        assertTrue(DetectedPromoStore.promos.value.isEmpty())
    }

    @Test
    fun `promo notification formatting includes promo code when present`() {
        val huecaWithCode = HuecaWithDistance(
            hueca = Hueca(
                id = "h1",
                name = "Asadero El Paso",
                neighborhood = "La Floresta",
                promoActive = true,
                promoTitle = "2x1 Parrillada",
                promoDiscountPercent = 25L,
                promoCode = "PARRILLA25"
            ),
            distanceKm = 0.8,
            isFavorite = false
        )
        val msgWithCode = PromoNotificationHelper.formatNearbyPromoMessage(huecaWithCode)
        assertTrue(msgWithCode.contains("Código: PARRILLA25"))
        assertTrue(msgWithCode.contains("-25%"))

        val huecaWithoutCode = huecaWithCode.copy(
            hueca = huecaWithCode.hueca.copy(promoCode = null)
        )
        val msgWithoutCode = PromoNotificationHelper.formatNearbyPromoMessage(huecaWithoutCode)
        assertFalse(msgWithoutCode.contains("Código:"))
    }

    @Test
    fun `auth screen displays branding pills and google sign in button`() {
        composeRule.setContent {
            HuequitasTheme {
                AuthScreen(onAuthSuccess = {})
            }
        }

        composeRule.onNodeWithText("Huequitas").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Reseñas a Google").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Promos Delivery y Tiendas").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("google_sign_in_button").performScrollTo().assertIsDisplayed()
    }

    @Test
    fun `promos radar tab renders permission prompt and detected promos`() {
        val sampleDetected = listOf(
            DetectedPromo(
                id = "rappi_1",
                sourcePackage = "com.grability.rappi",
                sourceAppName = "Rappi",
                category = PromoSourceCategory.DELIVERY,
                title = "40% OFF en combos",
                body = "Aplica con código RAPPI40 en locales participantes",
                discountBadge = "-40%",
                detectedAtMillis = System.currentTimeMillis(),
                promoCode = "RAPPI40"
            ),
            DetectedPromo(
                id = "kfc_1",
                sourcePackage = "com.kfc.latam",
                sourceAppName = "KFC",
                category = PromoSourceCategory.STORE,
                title = "Mega Box 2x1",
                body = "Solo hoy en app",
                discountBadge = "2x1",
                detectedAtMillis = System.currentTimeMillis()
            )
        )
        val sampleNearbyHuecas = listOf(
            HuecaWithDistance(
                hueca = Hueca(
                    id = "hueca_promo_1",
                    name = "Tacos del Parque",
                    neighborhood = "La Mariscal",
                    promoActive = true,
                    promoTitle = "3x2 Tacos al pastor",
                    promoDiscountPercent = 30L,
                    promoCode = "TACOS30"
                ),
                distanceKm = 0.6,
                isFavorite = false
            )
        )

        composeRule.setContent {
            HuequitasTheme {
                PromosRadarTab(
                    detectedPromos = sampleDetected,
                    nearbyHuecaPromos = sampleNearbyHuecas,
                    isListenerPermissionGranted = false,
                    onOpenListenerSettings = {},
                    onDismissDetectedPromo = {},
                    onClearAllDetectedPromos = {},
                    onOpenHuecaDetails = {}
                )
            }
        }

        composeRule.onNodeWithTag("enable_promo_listener_button").assertIsDisplayed()
        composeRule.onNodeWithTag("promos_radar_list").performScrollToNode(hasText("40% OFF en combos"))
        composeRule.onNodeWithText("40% OFF en combos").assertIsDisplayed()
        composeRule.onNodeWithTag("promos_radar_list").performScrollToNode(hasTestTag("detected_promo_code_rappi_1"))
        composeRule.onNodeWithTag("detected_promo_code_rappi_1").assertIsDisplayed()
        composeRule.onNodeWithTag("promos_radar_list").performScrollToNode(hasText("Mega Box 2x1"))
        composeRule.onNodeWithText("Mega Box 2x1").assertIsDisplayed()
        composeRule.onNodeWithTag("promos_radar_list").performScrollToNode(hasTestTag("nearby_hueca_promo_code_hueca_promo_1"))
        composeRule.onNodeWithTag("nearby_hueca_promo_code_hueca_promo_1").assertIsDisplayed()

        composeRule.onNodeWithTag("promos_radar_list").performScrollToNode(hasTestTag("promo_go_store_kfc_1"))
        composeRule.onNodeWithTag("promo_go_store_kfc_1").assertIsDisplayed()
        composeRule.onNodeWithTag("promo_order_app_kfc_1").assertIsDisplayed()

        // Tapping "App o Delivery" opens decision sheet with store app and delivery apps
        composeRule.onNodeWithTag("promo_order_app_kfc_1").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("order_options_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("sheet_go_direct_store_button").assertIsDisplayed()
        composeRule.onNodeWithTag("order_option_kfc").assertIsDisplayed()
        composeRule.onNodeWithTag("order_option_rappi").assertIsDisplayed()
    }

    @Test
    fun `store query and order app options support store and delivery choices`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val rappiKfcPromo = DetectedPromo(
            id = "rk1",
            sourcePackage = "com.grability.rappi",
            sourceAppName = "Rappi",
            category = PromoSourceCategory.DELIVERY,
            title = "35% OFF en KFC",
            body = "Válido hoy",
            discountBadge = "-35%",
            detectedAtMillis = System.currentTimeMillis()
        )
        assertEquals("KFC", RecognizedPromoApps.extractStoreQuery(rappiKfcPromo))

        val options = RecognizedPromoApps.buildOrderOptionsForPromo(
            context = context,
            sourcePackage = rappiKfcPromo.sourcePackage,
            sourceAppName = rappiKfcPromo.sourceAppName,
            sourceCategory = rappiKfcPromo.category,
            promoText = "${rappiKfcPromo.title} ${rappiKfcPromo.body}"
        )
        assertTrue(options.any { it.id == "kfc" && it.category == PromoSourceCategory.STORE })
        assertTrue(options.any { it.id == "rappi" && it.category == PromoSourceCategory.DELIVERY && it.isSourceApp })
        assertTrue(options.any { it.id == "ubereats" && it.category == PromoSourceCategory.DELIVERY })
    }

    @Test
    fun `promos radar blocks promos and shows offline gate when disconnected`() {
        val sampleDetected = listOf(
            DetectedPromo(
                id = "rappi_offline",
                sourcePackage = "com.grability.rappi",
                sourceAppName = "Rappi",
                category = PromoSourceCategory.DELIVERY,
                title = "40% OFF en combos",
                body = "Solo hoy",
                discountBadge = "-40%",
                detectedAtMillis = System.currentTimeMillis()
            )
        )

        composeRule.setContent {
            HuequitasTheme {
                PromosRadarTab(
                    detectedPromos = sampleDetected,
                    nearbyHuecaPromos = emptyList(),
                    isOnline = false,
                    isListenerPermissionGranted = false,
                    onOpenListenerSettings = {},
                    onDismissDetectedPromo = {},
                    onClearAllDetectedPromos = {},
                    onOpenHuecaDetails = {}
                )
            }
        }

        composeRule.onNodeWithTag("promos_offline_gate").assertIsDisplayed()
        composeRule.onNodeWithTag("promos_retry_connection_button").assertIsDisplayed()
        composeRule.onNodeWithTag("detected_promo_card_rappi_offline").assertDoesNotExist()

        val context = ApplicationProvider.getApplicationContext<Context>()
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val activeNetwork = cm.activeNetwork
        assertNotNull(activeNetwork)
        val caps = ShadowNetworkCapabilities.newInstance()
        Shadows.shadowOf(caps).addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        Shadows.shadowOf(caps).addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        Shadows.shadowOf(cm).setNetworkCapabilities(activeNetwork, caps)
        assertTrue(NetworkMonitor.isOnline(context))

        Shadows.shadowOf(caps).removeTransportType(NetworkCapabilities.TRANSPORT_WIFI)
        assertFalse(NetworkMonitor.isOnline(context))
    }

    @Test
    fun `hueca detail sheet renders promo code chip when promo code exists`() {
        val sampleHueca = HuecaWithDistance(
            hueca = Hueca(
                id = "h_code",
                userId = "u_other",
                authorName = "Chef Urbano",
                name = "Cevichería La 10",
                neighborhood = "La Floresta",
                address = "Av. Coruña",
                hoursText = "11:00 - 22:00",
                promoActive = true,
                promoTitle = "2x1 en ceviche mixto",
                promoDiscountPercent = 25L,
                promoCode = "CEVICHE25",
                ratingSum = 5.0,
                reviewCount = 1L
            ),
            distanceKm = 0.4,
            isFavorite = false
        )

        composeRule.setContent {
            HuequitasTheme {
                HuecaDetailSheet(
                    item = sampleHueca,
                    currentUserId = "u_viewer",
                    reviewsState = UiState.Success(emptyList<HuecaReview>()),
                    isSubmitting = false,
                    onToggleFavorite = {},
                    onSubmitReview = { _, _, _, _, _ -> },
                    onUpdatePromo = { _, _, _, _, _ -> },
                    onDeleteHueca = {},
                    onDeleteReview = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("detail_promo_code_chip").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Código promocional: CEVICHE25").assertIsDisplayed()
    }

    @Test
    fun `add hueca sheet syncs async gps location shows inline errors and submits valid location`() {
        val gpsState = mutableStateOf<GeoPoint?>(null)
        var capturedName: String? = null
        var capturedLat = 0.0
        var capturedLng = 0.0

        composeRule.setContent {
            HuequitasTheme {
                AddHuecaSheet(
                    userLocation = gpsState.value,
                    isSubmitting = false,
                    errorMessage = "Error de prueba al guardar",
                    isOnline = true,
                    onRequestGpsLocation = {
                        gpsState.value = GeoPoint(-0.1807, -78.4678)
                    },
                    onCreateHueca = { name, _, _, _, _, _, _, _, _, _, _, _, _, lat, lng, _, _, _ ->
                        capturedName = name
                        capturedLat = lat
                        capturedLng = lng
                    },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("add_hueca_error_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("add_hueca_missing_fields_hint").performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithTag("use_gps_pin_button").performScrollTo().performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("picked_coordinates_label").performScrollTo()
        composeRule.onNodeWithText("-0.1807, -78.4678").assertIsDisplayed()

        composeRule.onNodeWithTag("input_hueca_name").performScrollTo().performTextInput("Fritada Don Luis")
        composeRule.onNodeWithTag("input_hueca_neighborhood").performScrollTo().performTextInput("La Floresta")
        composeRule.onNodeWithTag("input_hueca_address").performScrollTo().performTextInput("Av. Coruña y Madrid")
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("publish_hueca_button").performScrollTo().performClick()
        composeRule.waitForIdle()

        assertEquals("Fritada Don Luis", capturedName)
        assertEquals(-0.1807, capturedLat, 0.0001)
        assertEquals(-78.4678, capturedLng, 0.0001)
    }

    @Test
    fun `navigation intents and update urls reject unsafe schemes and untrusted hosts`() {
        assertTrue(NavigationIntents.isValidGoogleMapsLinkOrPlaceId(""))
        assertTrue(NavigationIntents.isValidGoogleMapsLinkOrPlaceId("ChIJN1t_tDeuEmsRUsoyG83frY4"))
        assertTrue(NavigationIntents.isValidGoogleMapsLinkOrPlaceId("https://maps.google.com/?q=-0.2,-78.4"))
        assertTrue(NavigationIntents.isValidGoogleMapsLinkOrPlaceId("https://www.google.com/maps/place/Test"))
        assertTrue(NavigationIntents.isValidGoogleMapsLinkOrPlaceId("https://maps.app.goo.gl/abc123"))

        assertFalse(NavigationIntents.isValidGoogleMapsLinkOrPlaceId("javascript:alert(1)"))
        assertFalse(NavigationIntents.isValidGoogleMapsLinkOrPlaceId("http://maps.google.com/?q=1,1"))
        assertFalse(NavigationIntents.isValidGoogleMapsLinkOrPlaceId("https://www.google.com/search?q=phish"))
        assertFalse(NavigationIntents.isValidGoogleMapsLinkOrPlaceId("https://evil.example/maps"))

        assertTrue(GitHubUpdateManager.isAllowedUpdateUrl("https://github.com/frankaerazo/huequitas/releases/latest"))
        assertTrue(GitHubUpdateManager.isAllowedUpdateUrl("https://objects.githubusercontent.com/github-production-release-asset/foo.apk"))
        assertFalse(GitHubUpdateManager.isAllowedUpdateUrl("http://github.com/frankaerazo/huequitas/releases/latest"))
        assertFalse(GitHubUpdateManager.isAllowedUpdateUrl("https://malicious.example.com/fake.apk"))

        val sanitizedUpdate = GitHubUpdateManager.parseVersionJson(
            """
            {
              "versionCode": 9,
              "versionName": "1.9",
              "commitSha": "deadbeef",
              "mandatory": true,
              "apkUrl": "https://malicious.example.com/fake.apk",
              "releaseNotes": "Notas"
            }
            """.trimIndent(),
            "frankaerazo/huequitas"
        )
        assertNotNull(sanitizedUpdate)
        assertEquals(
            "https://github.com/frankaerazo/huequitas/releases/latest/download/Huequitas.apk",
            sanitizedUpdate?.apkUrl
        )
    }

    @Test
    fun `firestore error handler omits email and sensitive user identifiers`() {
        val json = handleFirestoreError(
            exception = IllegalStateException("Secret internal exception user@example.com uid=abc123"),
            operationType = OperationType.CREATE,
            path = "huecas/h1?token=secret"
        )
        assertFalse(json.contains("@"))
        assertFalse(json.contains("user@example.com"))
        assertFalse(json.contains("token=secret"))
        val parsed = org.json.JSONObject(json)
        assertEquals("create", parsed.getString("operationType"))
        assertEquals("huecas/h1", parsed.getString("path"))
    }

    @Test
    fun `hueca detail sheet renders inline error and offline banners`() {
        val sampleHueca = HuecaWithDistance(
            hueca = Hueca(
                id = "h_err",
                userId = "u_other",
                authorName = "Chef Urbano",
                name = "Empanadas de Morocho",
                neighborhood = "Centro",
                address = "Calle Ronda"
            ),
            distanceKm = 0.5,
            isFavorite = false
        )

        composeRule.setContent {
            HuequitasTheme {
                HuecaDetailSheet(
                    item = sampleHueca,
                    currentUserId = "u_viewer",
                    reviewsState = UiState.Success(emptyList<HuecaReview>()),
                    isSubmitting = false,
                    errorMessage = "No se pudo publicar tu reseña.",
                    isOnline = false,
                    onToggleFavorite = {},
                    onSubmitReview = { _, _, _, _, _ -> },
                    onUpdatePromo = { _, _, _, _, _ -> },
                    onDeleteHueca = {},
                    onDeleteReview = {},
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("detail_offline_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("detail_error_banner").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("No se pudo publicar tu reseña.").assertIsDisplayed()
    }

    @Test
    fun `add hueca sheet flags invalid google maps url before submission`() {
        var submitCount = 0
        composeRule.setContent {
            HuequitasTheme {
                AddHuecaSheet(
                    userLocation = GeoPoint(-0.18, -78.47),
                    isSubmitting = false,
                    isOnline = true,
                    onRequestGpsLocation = {},
                    onCreateHueca = { _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _, _ ->
                        submitCount++
                    },
                    onDismiss = {}
                )
            }
        }

        composeRule.onNodeWithTag("input_hueca_name").performScrollTo().performTextInput("Mote Pillo")
        composeRule.onNodeWithTag("input_hueca_neighborhood").performScrollTo().performTextInput("Centro")
        composeRule.onNodeWithTag("input_hueca_address").performScrollTo().performTextInput("Calle 10")
        composeRule.onNodeWithTag("input_google_maps_link").performScrollTo().performTextInput("https://evil.example/fake")
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Usa un enlace HTTPS de Google Maps o un Place ID (ChIJ...).")
            .performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("publish_hueca_button").performScrollTo().performClick()
        assertEquals(0, submitCount)
    }

    @Test
    fun `uber map uses light gray positron style without black mode and formats eta with peek strip`() {
        assertEquals(listOf(MapLayerStyle.LIGHT), MapLayerStyle.entries)
        assertFalse(MapLayerStyle.entries.any { it.name.contains("DARK") || it.name.contains("SATELLITE") })

        val urls = UberVectorMapConfig.styleUrls()
        assertTrue(urls.all { it == "https://tiles.openfreemap.org/styles/positron" })
        assertTrue(urls.none { it.contains("cartocdn") || it.contains("key=", ignoreCase = true) })

        assertEquals("1 min", formatUberEta(0.05))
        assertEquals("6 min", formatUberEta(0.5))
        assertEquals("14 min", formatUberEta(5.0))

        val item1 = HuecaWithDistance(
            hueca = Hueca(
                id = "uber_1",
                name = "Hornado Don Pepe",
                neighborhood = "La Floresta",
                cuisine = CuisineType.TIPICA.name,
                promoActive = true,
                promoDiscountPercent = 20L,
                ratingSum = 4.9,
                reviewCount = 1L
            ),
            distanceKm = 0.5,
            isFavorite = false
        )
        val item2 = HuecaWithDistance(
            hueca = Hueca(
                id = "uber_2",
                name = "Tacos Midnight",
                neighborhood = "La Mariscal",
                cuisine = CuisineType.TACOS.name,
                ratingSum = 4.7,
                reviewCount = 1L
            ),
            distanceKm = 5.0,
            isFavorite = true
        )

        var selectedId: String? = null
        composeRule.setContent {
            HuequitasTheme {
                UberNearbyPeekStrip(
                    huecas = listOf(item1, item2),
                    onSelectHueca = { selectedId = it.hueca.id }
                )
            }
        }

        composeRule.onNodeWithTag("uber_nearby_peek_strip").assertIsDisplayed()
        composeRule.onNodeWithTag("peek_card_uber_1").assertIsDisplayed()
        composeRule.onNodeWithText("6 min").assertIsDisplayed()
        composeRule.onNodeWithText("-20% COMBO").assertIsDisplayed()
        composeRule.onNodeWithTag("peek_card_uber_1").performClick()
        assertEquals("uber_1", selectedId)
    }

    @Test
    fun `main activity launches without crashing`() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        val activity = controller.get()
        assertNotNull(activity)
    }
}
