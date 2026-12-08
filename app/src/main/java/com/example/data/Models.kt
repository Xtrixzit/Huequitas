package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class CuisineType(val label: String, val shortLabel: String) {
    PARRILLA("Parrilla & Asados", "Parrilla"),
    MARISCOS("Mariscos & Ceviches", "Mariscos"),
    TIPICA("Comida Típica", "Típica"),
    TACOS("Tacos & Antojos", "Tacos"),
    BURGERS("Burgers & Street", "Burgers"),
    ASIATICA("Asiática & Ramen", "Asiática"),
    CAFES("Cafés & Postres", "Cafés"),
    NOCTURNA("Nocturna & 24h", "Nocturna");

    companion object {
        fun fromRaw(raw: String?): CuisineType =
            entries.firstOrNull { it.name == raw } ?: TIPICA
    }
}

enum class PriceRange(val symbol: String, val label: String) {
    BUDGET("$", "Económica ($)"),
    MODERATE("$$", "Moderada ($$)"),
    SPECIAL("$$$", "Especial ($$$)");

    companion object {
        fun fromSymbol(raw: String?): PriceRange =
            entries.firstOrNull { it.symbol == raw } ?: BUDGET
    }
}

@Keep
@IgnoreExtraProperties
data class Hueca(
    @DocumentId val id: String = "",
    val userId: String = "",
    val authorName: String = "",
    val visibility: String = "public",
    val name: String = "",
    val cuisine: String = CuisineType.TIPICA.name,
    val priceRange: String = PriceRange.BUDGET.symbol,
    val neighborhood: String = "",
    val address: String = "",
    val description: String = "",
    val hoursText: String = "",
    val open24h: Boolean = false,
    val promoActive: Boolean = false,
    val promoTitle: String = "",
    val promoDiscountPercent: Long = 0L,
    val promoCode: String? = null,
    val googleMapsLink: String? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val photoBase64: String? = null,
    val ratingSum: Double = 0.0,
    val reviewCount: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val cuisineType: CuisineType
        get() = CuisineType.fromRaw(cuisine)

    val priceTier: PriceRange
        get() = PriceRange.fromSymbol(priceRange)

    val averageRating: Double
        get() = if (reviewCount > 0L) (ratingSum / reviewCount.toDouble()).coerceIn(0.0, 5.0) else 0.0

    val cleanPromoCode: String?
        get() = promoCode?.trim()?.takeIf { it.isNotEmpty() }

    val promoBadgeText: String
        get() = when {
            !promoActive -> ""
            promoDiscountPercent > 0L -> "-${promoDiscountPercent}% COMBO"
            else -> "PROMO COMBO"
        }
}

@Keep
@IgnoreExtraProperties
data class HuecaReview(
    @DocumentId val id: String = "",
    val userId: String = "",
    val huecaId: String = "",
    val authorName: String = "",
    val visibility: String = "public",
    val rating: Long = 5L,
    val comment: String = "",
    val photoBase64: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FavoriteEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val huecaId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)
