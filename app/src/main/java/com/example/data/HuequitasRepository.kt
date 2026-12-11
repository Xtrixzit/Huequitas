package com.example.data

import android.content.Context
import com.example.R
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import com.example.util.NavigationIntents
import com.example.util.PromoNotificationHelper
import java.util.Locale

class HuequitasRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("Debes iniciar sesión con Google antes de continuar.")

    private fun currentAuthorName(): String =
        auth.currentUser?.displayName?.takeIf { it.isNotBlank() }?.take(80)
            ?: auth.currentUser?.email?.substringBefore("@")?.take(80)
            ?: "Foodie Urbano"

    fun observePublicHuecas(): Flow<List<Hueca>> = flow {
        val uid = requireUserId()
        val path = "huecas"
        emitAll(
            db.collection(path)
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        Hueca::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: (System.currentTimeMillis() / 1000L) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun fetchActivePromoHuecasOnce(): Result<List<Hueca>> {
        val path = "huecas"
        return try {
            requireUserId()
            val snapshot = db.collection(path)
                .whereEqualTo("visibility", "public")
                .whereEqualTo("promoActive", true)
                .get()
                .await()
            val items = snapshot.toObjects(
                Hueca::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
            Result.success(items)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.LIST, path)
            Result.failure(e)
        }
    }

    fun observeReviews(huecaId: String): Flow<List<HuecaReview>> = flow {
        val uid = requireUserId()
        require(huecaId.isNotBlank()) { "El ID de la hueca no puede estar vacío." }
        val path = "huecas/$huecaId/reviews"
        emitAll(
            db.collection("huecas")
                .document(huecaId)
                .collection("reviews")
                .whereEqualTo("visibility", "public")
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        HuecaReview::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt?.seconds ?: (System.currentTimeMillis() / 1000L) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeFavoriteIds(userId: String): Flow<Set<String>> = flow {
        val uid = requireUserId()
        check(uid == userId) { "Sesión de usuario modificada; consulta cancelada." }
        val path = "users/$uid/favorites"
        emitAll(
            db.collection("users")
                .document(uid)
                .collection("favorites")
                .snapshots()
                .map { snapshot ->
                    snapshot.documents.map { it.id }.toSet()
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    suspend fun createHueca(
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
        promoCode: String? = null,
        googleMapsLink: String?,
        latitude: Double,
        longitude: Double,
        initialRating: Int,
        initialReviewComment: String,
        photoBase64: String?
    ): Result<String> {
        var docPath = "huecas"
        return try {
            val uid = requireUserId()
            val cleanName = name.trim()
            val cleanNeighborhood = neighborhood.trim()
            val cleanAddress = address.trim()
            val cleanDescription = description.trim().take(500)
            val cleanHours = hoursText.trim().ifBlank { if (open24h) "24 horas" else "Todo el día" }.take(60)
            val cleanPromoTitle = if (promoActive) promoTitle.trim().take(100) else ""
            val cleanPromoDiscount = if (promoActive) promoDiscountPercent.coerceIn(0, 90).toLong() else 0L
            val cleanPromoCode = if (promoActive) normalizePromoCode(promoCode) else ""
            val cleanGoogleLink = googleMapsLink?.trim()?.takeIf { it.isNotBlank() }?.take(300)
            val cleanReview = initialReviewComment.trim().take(500)

            require(cleanName.length in 2..80) { "El nombre debe tener entre 2 y 80 caracteres." }
            require(cleanNeighborhood.length in 1..80) { "Ingresa el barrio o sector (máx. 80 caracteres)." }
            require(cleanAddress.length in 2..160) { "Ingresa la dirección o referencia (2 a 160 caracteres)." }
            require(latitude.isFinite() && longitude.isFinite() && latitude in -90.0..90.0 && longitude in -180.0..180.0) { "Coordenadas inválidas." }
            if (cleanGoogleLink != null) {
                require(NavigationIntents.isValidGoogleMapsLinkOrPlaceId(cleanGoogleLink)) {
                    "Usa un enlace HTTPS válido de Google Maps o un Place ID (ChIJ...)."
                }
            }
            if (photoBase64 != null) {
                require(photoBase64.length <= 350_000) { "La foto seleccionada es demasiado pesada." }
            }

            val huecaRef = db.collection("huecas").document()
            docPath = huecaRef.path
            val authorName = currentAuthorName()
            val hasInitialReview = cleanReview.isNotBlank()
            val clampedRating = initialRating.coerceIn(1, 5)

            val huecaPayload = buildMap<String, Any> {
                put("userId", uid)
                put("authorName", authorName)
                put("visibility", "public")
                put("name", cleanName)
                put("cuisine", cuisine.name)
                put("priceRange", priceRange.symbol)
                put("neighborhood", cleanNeighborhood)
                put("address", cleanAddress)
                put("description", cleanDescription)
                put("hoursText", cleanHours)
                put("open24h", open24h)
                put("promoActive", promoActive)
                put("promoTitle", cleanPromoTitle)
                put("promoDiscountPercent", cleanPromoDiscount)
                if (cleanPromoCode.isNotEmpty()) {
                    put("promoCode", cleanPromoCode)
                }
                if (cleanGoogleLink != null) {
                    put("googleMapsLink", cleanGoogleLink)
                }
                put("latitude", latitude)
                put("longitude", longitude)
                if (!photoBase64.isNullOrBlank()) {
                    put("photoBase64", photoBase64)
                }
                put("ratingSum", clampedRating.toDouble())
                put("reviewCount", 1L)
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }

            val reviewRef = huecaRef.collection("reviews").document()
            val reviewCommentText = if (hasInitialReview) {
                cleanReview
            } else {
                cleanDescription.ifBlank { "Hueca recomendada en $cleanNeighborhood" }
            }
            val reviewPayload = buildMap<String, Any> {
                put("userId", uid)
                put("huecaId", huecaRef.id)
                put("authorName", authorName)
                put("visibility", "public")
                put("rating", clampedRating.toLong())
                put("comment", reviewCommentText)
                if (!photoBase64.isNullOrBlank()) {
                    put("photoBase64", photoBase64)
                }
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }

            withTimeout(WRITE_TIMEOUT_MS) {
                db.runBatch { batch ->
                    batch.set(huecaRef, huecaPayload)
                    batch.set(reviewRef, reviewPayload)
                }.await()
            }

            Result.success(huecaRef.id)
        } catch (_: TimeoutCancellationException) {
            Result.failure(
                IllegalStateException("Sin conexión o tiempo de espera agotado al guardar en la nube. Verifica tu internet e intenta de nuevo.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateHuecaPromo(
        huecaId: String,
        promoActive: Boolean,
        promoTitle: String,
        promoDiscountPercent: Int,
        promoCode: String? = null
    ): Result<Unit> {
        val docPath = "huecas/$huecaId"
        return try {
            requireUserId()
            require(huecaId.isNotBlank()) { "Hueca inválida." }
            val cleanTitle = if (promoActive) promoTitle.trim().take(100) else ""
            val cleanDiscount = if (promoActive) promoDiscountPercent.coerceIn(0, 90).toLong() else 0L
            val cleanCode = if (promoActive) normalizePromoCode(promoCode) else ""
            withTimeout(WRITE_TIMEOUT_MS) {
                db.collection("huecas").document(huecaId).update(
                    mapOf(
                        "promoActive" to promoActive,
                        "promoTitle" to cleanTitle,
                        "promoDiscountPercent" to cleanDiscount,
                        "promoCode" to cleanCode,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.failure(
                IllegalStateException("Sin conexión o tiempo de espera agotado al actualizar la promoción.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    private fun normalizePromoCode(raw: String?): String =
        raw?.trim()
            ?.filter { it.isLetterOrDigit() || it == '_' || it == '-' }
            ?.uppercase(Locale.US)
            ?.take(40)
            .orEmpty()

    suspend fun addReview(
        huecaId: String,
        rating: Int,
        comment: String,
        photoBase64: String?
    ): Result<Unit> {
        var docPath = "huecas/$huecaId/reviews"
        return try {
            val uid = requireUserId()
            require(huecaId.isNotBlank()) { "Hueca inválida." }
            val cleanComment = comment.trim()
            require(cleanComment.length in 1..500) { "La reseña debe tener entre 1 y 500 caracteres." }
            val clampedRating = rating.coerceIn(1, 5)
            if (photoBase64 != null) {
                require(photoBase64.length <= 350_000) { "La foto seleccionada es demasiado pesada." }
            }

            val huecaRef = db.collection("huecas").document(huecaId)
            val reviewRef = huecaRef.collection("reviews").document()
            docPath = reviewRef.path

            val reviewPayload = buildMap<String, Any> {
                put("userId", uid)
                put("huecaId", huecaId)
                put("authorName", currentAuthorName())
                put("visibility", "public")
                put("rating", clampedRating.toLong())
                put("comment", cleanComment)
                if (!photoBase64.isNullOrBlank()) {
                    put("photoBase64", photoBase64)
                }
                put("createdAt", FieldValue.serverTimestamp())
                put("updatedAt", FieldValue.serverTimestamp())
            }

            withTimeout(WRITE_TIMEOUT_MS) {
                db.runBatch { batch ->
                    batch.set(reviewRef, reviewPayload)
                    batch.update(
                        huecaRef,
                        mapOf(
                            "ratingSum" to FieldValue.increment(clampedRating.toDouble()),
                            "reviewCount" to FieldValue.increment(1L),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }.await()
            }

            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.failure(
                IllegalStateException("Sin conexión o tiempo de espera agotado al publicar la reseña.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteHueca(huecaId: String): Result<Unit> {
        val docPath = "huecas/$huecaId"
        return try {
            requireUserId()
            require(huecaId.isNotBlank()) { "Hueca inválida." }
            withTimeout(WRITE_TIMEOUT_MS) {
                db.collection("huecas").document(huecaId).delete().await()
            }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.failure(
                IllegalStateException("Sin conexión o tiempo de espera agotado al eliminar la hueca.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteReview(huecaId: String, reviewId: String): Result<Unit> {
        val docPath = "huecas/$huecaId/reviews/$reviewId"
        return try {
            requireUserId()
            require(huecaId.isNotBlank() && reviewId.isNotBlank()) { "ID inválido." }
            withTimeout(WRITE_TIMEOUT_MS) {
                db.collection("huecas").document(huecaId)
                    .collection("reviews").document(reviewId)
                    .delete().await()
            }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.failure(
                IllegalStateException("Sin conexión o tiempo de espera agotado al borrar la reseña.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun toggleFavorite(huecaId: String, isCurrentlyFavorite: Boolean): Result<Unit> {
        var docPath = "users/${auth.currentUser?.uid ?: "unauthenticated"}/favorites/$huecaId"
        return try {
            val uid = requireUserId()
            require(huecaId.isNotBlank()) { "Hueca inválida." }
            val favRef = db.collection("users").document(uid)
                .collection("favorites").document(huecaId)
            docPath = favRef.path
            withTimeout(WRITE_TIMEOUT_MS) {
                if (isCurrentlyFavorite) {
                    favRef.delete().await()
                } else {
                    favRef.set(
                        mapOf(
                            "userId" to uid,
                            "huecaId" to huecaId,
                            "createdAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
            Result.success(Unit)
        } catch (_: TimeoutCancellationException) {
            Result.failure(
                IllegalStateException("Sin conexión o tiempo de espera agotado al actualizar favoritos.")
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteUserAccountAndData(context: Context): Result<Unit> {
        val user = auth.currentUser
            ?: return Result.failure(IllegalStateException("No hay sesión activa."))
        val uid = user.uid
        return try {
            val favSnap = db.collection("users").document(uid)
                .collection("favorites")
                .get()
                .await()
            if (!favSnap.isEmpty) {
                db.runBatch { batch ->
                    favSnap.documents.forEach { doc ->
                        batch.delete(doc.reference)
                    }
                }.await()
            }
            com.example.promo.DetectedPromoStore.clearAll(context)
            PromoNotificationHelper.clearSavedData(context)
            user.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException) {
            Result.failure(
                IllegalStateException(
                    "Por seguridad, cierra sesión, vuelve a entrar con Google y repite la eliminación de cuenta."
                )
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private companion object {
        const val WRITE_TIMEOUT_MS = 15_000L
    }
}
