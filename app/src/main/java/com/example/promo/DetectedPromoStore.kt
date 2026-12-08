package com.example.promo

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject

data class DetectedPromo(
    val id: String,
    val sourcePackage: String,
    val sourceAppName: String,
    val category: PromoSourceCategory,
    val title: String,
    val body: String,
    val discountBadge: String,
    val detectedAtMillis: Long,
    val promoCode: String? = null
)

object DetectedPromoStore {
    private const val PREFS_NAME = "huequitas_detected_promos_prefs"
    private const val KEY_PROMOS_JSON = "detected_promos_json"
    private const val MAX_ITEMS = 40

    private val lock = Any()
    private val _promos = MutableStateFlow<List<DetectedPromo>>(emptyList())
    val promos: StateFlow<List<DetectedPromo>> = _promos.asStateFlow()

    private var loaded = false

    fun loadIfNeeded(context: Context) {
        if (loaded) return
        synchronized(lock) {
            if (loaded) return
            val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            val raw = prefs.getString(KEY_PROMOS_JSON, null)
            _promos.value = parseJson(raw)
            loaded = true
        }
    }

    fun addOrUpdate(context: Context, promo: DetectedPromo) {
        synchronized(lock) {
            loadIfNeeded(context)
            val current = _promos.value.toMutableList()
            // Deduplicate identical title+package within 6 hours
            val sixHoursMs = 6 * 60 * 60 * 1000L
            current.removeAll { existing ->
                existing.sourcePackage == promo.sourcePackage &&
                    existing.title.equals(promo.title, ignoreCase = true) &&
                    (promo.detectedAtMillis - existing.detectedAtMillis) < sixHoursMs
            }
            current.add(0, promo)
            val trimmed = current.take(MAX_ITEMS)
            _promos.value = trimmed
            persist(context, trimmed)
        }
    }

    fun removePromo(context: Context, promoId: String) {
        synchronized(lock) {
            loadIfNeeded(context)
            val updated = _promos.value.filterNot { it.id == promoId }
            _promos.value = updated
            persist(context, updated)
        }
    }

    fun clearAll(context: Context) {
        synchronized(lock) {
            _promos.value = emptyList()
            persist(context, emptyList())
        }
    }

    private fun persist(context: Context, items: List<DetectedPromo>) {
        val arr = JSONArray()
        items.forEach { item ->
            arr.put(
                JSONObject().apply {
                    put("id", item.id)
                    put("sourcePackage", item.sourcePackage)
                    put("sourceAppName", item.sourceAppName)
                    put("category", item.category.name)
                    put("title", item.title)
                    put("body", item.body)
                    put("discountBadge", item.discountBadge)
                    put("detectedAtMillis", item.detectedAtMillis)
                    if (!item.promoCode.isNullOrBlank()) {
                        put("promoCode", item.promoCode.trim())
                    }
                }
            )
        }
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PROMOS_JSON, arr.toString())
            .apply()
    }

    private fun parseJson(raw: String?): List<DetectedPromo> {
        if (raw.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val categoryName = obj.optString("category", PromoSourceCategory.DELIVERY.name)
                    val category = PromoSourceCategory.entries.firstOrNull { it.name == categoryName }
                        ?: PromoSourceCategory.DELIVERY
                    add(
                        DetectedPromo(
                            id = obj.optString("id"),
                            sourcePackage = obj.optString("sourcePackage"),
                            sourceAppName = obj.optString("sourceAppName"),
                            category = category,
                            title = obj.optString("title"),
                            body = obj.optString("body"),
                            discountBadge = obj.optString("discountBadge", "PROMO"),
                            detectedAtMillis = obj.optLong("detectedAtMillis", 0L),
                            promoCode = obj.optString("promoCode", "").trim().takeIf { it.isNotEmpty() }
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
