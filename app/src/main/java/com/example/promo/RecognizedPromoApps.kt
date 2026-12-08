package com.example.promo

enum class PromoSourceCategory(val label: String) {
    DELIVERY("Delivery"),
    STORE("Tiendas y Cadenas")
}

data class RecognizedAppInfo(
    val displayName: String,
    val category: PromoSourceCategory
)

object RecognizedPromoApps {
    private val exactPackages = mapOf(
        // Delivery apps
        "com.grability.rappi" to RecognizedAppInfo("Rappi", PromoSourceCategory.DELIVERY),
        "com.ubercab.eats" to RecognizedAppInfo("Uber Eats", PromoSourceCategory.DELIVERY),
        "com.pedidosya" to RecognizedAppInfo("PedidosYa", PromoSourceCategory.DELIVERY),
        "com.pedidosya.android" to RecognizedAppInfo("PedidosYa", PromoSourceCategory.DELIVERY),
        "com.xiaojukeji.didi.food.customer" to RecognizedAppInfo("DiDi Food", PromoSourceCategory.DELIVERY),
        "com.didiglobal.passenger" to RecognizedAppInfo("DiDi", PromoSourceCategory.DELIVERY),
        "com.dd.doordash" to RecognizedAppInfo("DoorDash", PromoSourceCategory.DELIVERY),
        "com.glovo" to RecognizedAppInfo("Glovo", PromoSourceCategory.DELIVERY),
        "br.com.brainweb.ifood" to RecognizedAppInfo("iFood", PromoSourceCategory.DELIVERY),
        "com.deliveroo.orderapp" to RecognizedAppInfo("Deliveroo", PromoSourceCategory.DELIVERY),
        "com.justeat.app.es" to RecognizedAppInfo("Just Eat", PromoSourceCategory.DELIVERY),

        // Recognized restaurant & store apps
        "com.mcdonalds.app" to RecognizedAppInfo("McDonald's", PromoSourceCategory.STORE),
        "com.mcdonalds.mobileapp" to RecognizedAppInfo("McDonald's", PromoSourceCategory.STORE),
        "com.kfc.latam" to RecognizedAppInfo("KFC", PromoSourceCategory.STORE),
        "com.yum.kfc" to RecognizedAppInfo("KFC", PromoSourceCategory.STORE),
        "com.kfc.ec" to RecognizedAppInfo("KFC", PromoSourceCategory.STORE),
        "com.kfc.pe" to RecognizedAppInfo("KFC", PromoSourceCategory.STORE),
        "com.kfc.co" to RecognizedAppInfo("KFC", PromoSourceCategory.STORE),
        "com.burgerking.latam" to RecognizedAppInfo("Burger King", PromoSourceCategory.STORE),
        "com.emn8.mobilem8.nativeapp.bk" to RecognizedAppInfo("Burger King", PromoSourceCategory.STORE),
        "com.dominospizza" to RecognizedAppInfo("Domino's Pizza", PromoSourceCategory.STORE),
        "com.dominos.latam" to RecognizedAppInfo("Domino's Pizza", PromoSourceCategory.STORE),
        "com.pizzahut" to RecognizedAppInfo("Pizza Hut", PromoSourceCategory.STORE),
        "com.yum.pizzahut" to RecognizedAppInfo("Pizza Hut", PromoSourceCategory.STORE),
        "com.papajohns.android" to RecognizedAppInfo("Papa John's", PromoSourceCategory.STORE),
        "com.starbucks.mobilecard" to RecognizedAppInfo("Starbucks", PromoSourceCategory.STORE),
        "com.starbucks.latam" to RecognizedAppInfo("Starbucks", PromoSourceCategory.STORE),
        "com.juanvaldez.app" to RecognizedAppInfo("Juan Valdez", PromoSourceCategory.STORE),
        "com.subway.mobile.subwayapp03" to RecognizedAppInfo("Subway", PromoSourceCategory.STORE),
        "com.popeyes.android" to RecognizedAppInfo("Popeyes", PromoSourceCategory.STORE),
        "com.littlecaesars" to RecognizedAppInfo("Little Caesars", PromoSourceCategory.STORE),
        "com.dunkinbrands.otgo" to RecognizedAppInfo("Dunkin'", PromoSourceCategory.STORE)
    )

    private val keywordMatchers = listOf(
        "rappi" to RecognizedAppInfo("Rappi", PromoSourceCategory.DELIVERY),
        "ubercab.eats" to RecognizedAppInfo("Uber Eats", PromoSourceCategory.DELIVERY),
        "ubereats" to RecognizedAppInfo("Uber Eats", PromoSourceCategory.DELIVERY),
        "pedidosya" to RecognizedAppInfo("PedidosYa", PromoSourceCategory.DELIVERY),
        "didi.food" to RecognizedAppInfo("DiDi Food", PromoSourceCategory.DELIVERY),
        "didifood" to RecognizedAppInfo("DiDi Food", PromoSourceCategory.DELIVERY),
        "doordash" to RecognizedAppInfo("DoorDash", PromoSourceCategory.DELIVERY),
        "glovo" to RecognizedAppInfo("Glovo", PromoSourceCategory.DELIVERY),
        "ifood" to RecognizedAppInfo("iFood", PromoSourceCategory.DELIVERY),
        "deliveroo" to RecognizedAppInfo("Deliveroo", PromoSourceCategory.DELIVERY),
        "mcdonalds" to RecognizedAppInfo("McDonald's", PromoSourceCategory.STORE),
        ".kfc" to RecognizedAppInfo("KFC", PromoSourceCategory.STORE),
        "burgerking" to RecognizedAppInfo("Burger King", PromoSourceCategory.STORE),
        "dominos" to RecognizedAppInfo("Domino's Pizza", PromoSourceCategory.STORE),
        "pizzahut" to RecognizedAppInfo("Pizza Hut", PromoSourceCategory.STORE),
        "papajohns" to RecognizedAppInfo("Papa John's", PromoSourceCategory.STORE),
        "starbucks" to RecognizedAppInfo("Starbucks", PromoSourceCategory.STORE),
        "juanvaldez" to RecognizedAppInfo("Juan Valdez", PromoSourceCategory.STORE),
        "subway" to RecognizedAppInfo("Subway", PromoSourceCategory.STORE),
        "popeyes" to RecognizedAppInfo("Popeyes", PromoSourceCategory.STORE),
        "littlecaesars" to RecognizedAppInfo("Little Caesars", PromoSourceCategory.STORE),
        "dunkin" to RecognizedAppInfo("Dunkin'", PromoSourceCategory.STORE)
    )

    private val promoKeywordRegex = Regex(
        pattern = "\\b(\\d{1,2}\\s*%|2x1|3x2|combo|combos|descuento|dscto|dcto|promo|promoci[oó]n|oferta|cup[oó]n|c[oó]digo|gratis|off|rebaja|ahorra|flash|happy\\s*hour)\\b",
        option = RegexOption.IGNORE_CASE
    )

    private val percentRegex = Regex("(\\d{1,2})\\s*%")
    private val multiBuyRegex = Regex("\\b(2x1|3x2|2\\s*x\\s*1|3\\s*x\\s*2)\\b", RegexOption.IGNORE_CASE)
    private val explicitPromoCodeRegex = Regex(
        pattern = "(?:c[oó]digo|cup[oó]n|promo\\s*code|code|clave)(?:\\s+(?:promocional|promo|de\\s+descuento|es|con))?\\s*[:#\\-]?\\s*['\"«“]?#?([A-Za-z0-9][A-Za-z0-9_-]{2,23})['\"»”]?",
        option = RegexOption.IGNORE_CASE
    )
    private val applyPromoCodeRegex = Regex(
        pattern = "(?:usa|ingresa|aplica|canjea|digita|coloca)\\s+(?:el\\s+)?(?:c[oó]digo|cup[oó]n)?\\s*[:#\\-]?\\s*['\"«“]?#?([A-Z0-9][A-Z0-9_-]{3,23})['\"»”]?"
    )
    private val nonCodeTokens = setOf(
        "PARA", "SOLO", "ESTE", "ESTA", "AQUI", "HACER", "DESDE", "HASTA", "TODOS", "TODAS",
        "NUEVO", "NUEVA", "COMBO", "OFERTA", "PROMO", "GRATIS", "DESCUENTO", "CODIGO", "CUPON",
        "HOY", "APP", "LOCAL", "TIENDA", "VALIDO", "ENVIO", "CON", "POR", "QUE", "MAS"
    )

    fun resolveApp(packageName: String): RecognizedAppInfo? {
        val exact = exactPackages[packageName]
        if (exact != null) return exact
        val lower = packageName.lowercase()
        return keywordMatchers.firstOrNull { (token, _) -> lower.contains(token) }?.second
    }

    fun isPromoNotification(title: String, body: String): Boolean {
        val combined = "$title $body".trim()
        if (combined.length < 4) return false
        return promoKeywordRegex.containsMatchIn(combined)
    }

    fun extractPromoCode(title: String, body: String): String? {
        val combined = "$title $body"
        val explicitMatches = explicitPromoCodeRegex.findAll(combined)
        for (match in explicitMatches) {
            val candidate = match.groupValues.getOrNull(1)?.trim()?.uppercase().orEmpty()
            if (isLikelyPromoCode(candidate, requireDigitOrLong = false)) {
                return candidate
            }
        }
        val applyMatches = applyPromoCodeRegex.findAll(combined)
        for (match in applyMatches) {
            val candidate = match.groupValues.getOrNull(1)?.trim()?.uppercase().orEmpty()
            if (isLikelyPromoCode(candidate, requireDigitOrLong = true)) {
                return candidate
            }
        }
        return null
    }

    private fun isLikelyPromoCode(candidate: String, requireDigitOrLong: Boolean): Boolean {
        if (candidate.length !in 3..24) return false
        if (candidate in nonCodeTokens) return false
        val hasLetter = candidate.any { it.isLetter() }
        val hasDigit = candidate.any { it.isDigit() }
        if (!hasLetter && !hasDigit) return false
        return if (requireDigitOrLong) hasDigit || candidate.length >= 5 else true
    }

    fun extractDiscountBadge(title: String, body: String): String {
        val combined = "$title $body"
        val pct = percentRegex.find(combined)?.groupValues?.getOrNull(1)?.toIntOrNull()
        if (pct != null && pct in 5..95) {
            return "-$pct%"
        }
        val multi = multiBuyRegex.find(combined)?.value?.replace(" ", "")?.lowercase()
        if (multi != null) {
            return multi
        }
        if (combined.contains("gratis", ignoreCase = true)) {
            return "GRATIS"
        }
        if (combined.contains("combo", ignoreCase = true)) {
            return "COMBO"
        }
        return "PROMO"
    }

    data class OrderAppOption(
        val id: String,
        val displayName: String,
        val category: PromoSourceCategory,
        val packageNames: List<String>,
        val isInstalled: Boolean,
        val isSourceApp: Boolean = false
    )

    private data class KnownAppCatalogEntry(
        val id: String,
        val displayName: String,
        val category: PromoSourceCategory,
        val packageNames: List<String>
    )

    private val deliveryCatalog = listOf(
        KnownAppCatalogEntry("rappi", "Rappi", PromoSourceCategory.DELIVERY, listOf("com.grability.rappi")),
        KnownAppCatalogEntry("ubereats", "Uber Eats", PromoSourceCategory.DELIVERY, listOf("com.ubercab.eats")),
        KnownAppCatalogEntry("pedidosya", "PedidosYa", PromoSourceCategory.DELIVERY, listOf("com.pedidosya", "com.pedidosya.android")),
        KnownAppCatalogEntry("didifood", "DiDi Food", PromoSourceCategory.DELIVERY, listOf("com.xiaojukeji.didi.food.customer", "com.didiglobal.passenger")),
        KnownAppCatalogEntry("doordash", "DoorDash", PromoSourceCategory.DELIVERY, listOf("com.dd.doordash")),
        KnownAppCatalogEntry("glovo", "Glovo", PromoSourceCategory.DELIVERY, listOf("com.glovo")),
        KnownAppCatalogEntry("ifood", "iFood", PromoSourceCategory.DELIVERY, listOf("br.com.brainweb.ifood"))
    )

    private val storeCatalog = listOf(
        KnownAppCatalogEntry("kfc", "KFC", PromoSourceCategory.STORE, listOf("com.kfc.latam", "com.yum.kfc", "com.kfc.ec", "com.kfc.pe", "com.kfc.co")),
        KnownAppCatalogEntry("mcdonalds", "McDonald's", PromoSourceCategory.STORE, listOf("com.mcdonalds.app", "com.mcdonalds.mobileapp")),
        KnownAppCatalogEntry("burgerking", "Burger King", PromoSourceCategory.STORE, listOf("com.burgerking.latam", "com.emn8.mobilem8.nativeapp.bk")),
        KnownAppCatalogEntry("dominos", "Domino's Pizza", PromoSourceCategory.STORE, listOf("com.dominospizza", "com.dominos.latam")),
        KnownAppCatalogEntry("pizzahut", "Pizza Hut", PromoSourceCategory.STORE, listOf("com.pizzahut", "com.yum.pizzahut")),
        KnownAppCatalogEntry("papajohns", "Papa John's", PromoSourceCategory.STORE, listOf("com.papajohns.android")),
        KnownAppCatalogEntry("starbucks", "Starbucks", PromoSourceCategory.STORE, listOf("com.starbucks.mobilecard", "com.starbucks.latam")),
        KnownAppCatalogEntry("juanvaldez", "Juan Valdez", PromoSourceCategory.STORE, listOf("com.juanvaldez.app")),
        KnownAppCatalogEntry("subway", "Subway", PromoSourceCategory.STORE, listOf("com.subway.mobile.subwayapp03")),
        KnownAppCatalogEntry("popeyes", "Popeyes", PromoSourceCategory.STORE, listOf("com.popeyes.android")),
        KnownAppCatalogEntry("littlecaesars", "Little Caesars", PromoSourceCategory.STORE, listOf("com.littlecaesars")),
        KnownAppCatalogEntry("dunkin", "Dunkin'", PromoSourceCategory.STORE, listOf("com.dunkinbrands.otgo"))
    )

    fun extractStoreQuery(promo: DetectedPromo): String {
        if (promo.category == PromoSourceCategory.STORE) {
            return promo.sourceAppName
        }
        val combined = "${promo.title} ${promo.body}"
        val matchedStore = storeCatalog.firstOrNull { entry ->
            combined.contains(entry.displayName, ignoreCase = true) ||
                combined.contains(entry.id, ignoreCase = true)
        }
        if (matchedStore != null) {
            return matchedStore.displayName
        }
        val merchantMatch = Regex(
            "(?:en|de)\\s+([A-ZÁÉÍÓÚÑ][A-Za-zÁÉÍÓÚáéíóúÑñ0-9'&\\- ]{2,28})"
        ).find(promo.title)?.groupValues?.getOrNull(1)?.trim()
        if (!merchantMatch.isNullOrBlank() &&
            !merchantMatch.equals("combos", ignoreCase = true) &&
            !merchantMatch.equals("tu pedido", ignoreCase = true)
        ) {
            return merchantMatch
        }
        return promo.title.ifBlank { promo.sourceAppName }
    }

    fun buildOrderOptionsForPromo(
        context: android.content.Context,
        sourcePackage: String? = null,
        sourceAppName: String? = null,
        sourceCategory: PromoSourceCategory? = null,
        promoText: String? = null
    ): List<OrderAppOption> {
        val pm = context.packageManager
        fun isAnyInstalled(pkgs: List<String>): Boolean =
            pkgs.any { pkg -> pm.getLaunchIntentForPackage(pkg) != null }

        val options = mutableListOf<OrderAppOption>()

        // If promo came from a specific store app (or mentions one), highlight its store app option
        val matchingStore = storeCatalog.firstOrNull { entry ->
            (sourcePackage != null && sourcePackage in entry.packageNames) ||
                (!sourceAppName.isNullOrBlank() && entry.displayName.equals(sourceAppName, ignoreCase = true)) ||
                (!promoText.isNullOrBlank() && promoText.contains(entry.displayName, ignoreCase = true))
        }
        if (matchingStore != null) {
            options.add(
                OrderAppOption(
                    id = matchingStore.id,
                    displayName = matchingStore.displayName,
                    category = PromoSourceCategory.STORE,
                    packageNames = matchingStore.packageNames,
                    isInstalled = isAnyInstalled(matchingStore.packageNames),
                    isSourceApp = true
                )
            )
        } else if (sourceCategory == PromoSourceCategory.STORE && !sourcePackage.isNullOrBlank() && !sourceAppName.isNullOrBlank()) {
            val pkgs = listOf(sourcePackage)
            options.add(
                OrderAppOption(
                    id = sourcePackage,
                    displayName = sourceAppName,
                    category = PromoSourceCategory.STORE,
                    packageNames = pkgs,
                    isInstalled = isAnyInstalled(pkgs),
                    isSourceApp = true
                )
            )
        }

        // Add all delivery apps (prioritizing source delivery app first, then installed ones)
        val deliveryOptions = deliveryCatalog.map { entry ->
            val isSource = (sourcePackage != null && sourcePackage in entry.packageNames) ||
                (!sourceAppName.isNullOrBlank() && entry.displayName.equals(sourceAppName, ignoreCase = true))
            OrderAppOption(
                id = entry.id,
                displayName = entry.displayName,
                category = PromoSourceCategory.DELIVERY,
                packageNames = entry.packageNames,
                isInstalled = isAnyInstalled(entry.packageNames),
                isSourceApp = isSource
            )
        }.sortedWith(
            compareByDescending<OrderAppOption> { it.isSourceApp }
                .thenByDescending { it.isInstalled }
        )

        options.addAll(deliveryOptions)
        return options
    }

    fun launchOrderAppOption(context: android.content.Context, option: OrderAppOption) {
        val pm = context.packageManager
        val launchIntent = option.packageNames
            .asSequence()
            .mapNotNull { pkg -> pm.getLaunchIntentForPackage(pkg) }
            .firstOrNull()

        if (launchIntent != null) {
            try {
                launchIntent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(launchIntent)
                return
            } catch (_: Exception) {
                // Fall through to Play Store
            }
        }

        val primaryPackage = option.packageNames.firstOrNull()
        val storeUri = if (!primaryPackage.isNullOrBlank()) {
            android.net.Uri.parse("https://play.google.com/store/apps/details?id=$primaryPackage")
        } else {
            android.net.Uri.parse("https://play.google.com/store/search?q=${android.net.Uri.encode(option.displayName)}&c=apps")
        }
        try {
            val intent = android.content.Intent(android.content.Intent.ACTION_VIEW, storeUri).apply {
                addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
        } catch (_: Exception) {
            android.widget.Toast.makeText(
                context,
                "No se pudo abrir ${option.displayName}",
                android.widget.Toast.LENGTH_SHORT
            ).show()
        }
    }
}
