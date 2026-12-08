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
}
