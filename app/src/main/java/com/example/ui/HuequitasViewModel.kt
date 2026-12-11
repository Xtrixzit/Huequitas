package com.example.ui

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.CuisineType
import com.example.data.Hueca
import com.example.data.HuecaReview
import com.example.data.HuequitasRepository
import com.example.data.PriceRange
import com.example.util.GeoPoint
import com.example.util.GeoUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class FilterState(
    val searchQuery: String = "",
    val selectedCuisines: Set<CuisineType> = emptySet(),
    val selectedPrices: Set<PriceRange> = emptySet(),
    val minRating: Double = 0.0,
    val onlyOpen24h: Boolean = false,
    val onlyWithPromo: Boolean = false,
    val maxDistanceKm: Double? = null
) {
    val activeFilterCount: Int
        get() = (if (selectedCuisines.isNotEmpty()) 1 else 0) +
            (if (selectedPrices.isNotEmpty()) 1 else 0) +
            (if (minRating > 0.0) 1 else 0) +
            (if (onlyOpen24h) 1 else 0) +
            (if (onlyWithPromo) 1 else 0) +
            (if (maxDistanceKm != null) 1 else 0)
}

data class HuecaWithDistance(
    val hueca: Hueca,
    val distanceKm: Double,
    val isFavorite: Boolean
)

@OptIn(ExperimentalCoroutinesApi::class)
class HuequitasViewModel(
    private val repository: HuequitasRepository,
    val currentUserId: String
) : ViewModel() {

    private val _filters = MutableStateFlow(FilterState())
    val filters: StateFlow<FilterState> = _filters.asStateFlow()

    private val _userLocation = MutableStateFlow<GeoPoint?>(null)
    val userLocation: StateFlow<GeoPoint?> = _userLocation.asStateFlow()

    private val _selectedHuecaId = MutableStateFlow<String?>(null)
    val selectedHuecaId: StateFlow<String?> = _selectedHuecaId.asStateFlow()

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _feedbackMessage = MutableStateFlow<String?>(null)
    val feedbackMessage: StateFlow<String?> = _feedbackMessage.asStateFlow()

    private val _addHuecaError = MutableStateFlow<String?>(null)
    val addHuecaError: StateFlow<String?> = _addHuecaError.asStateFlow()

    private val _detailError = MutableStateFlow<String?>(null)
    val detailError: StateFlow<String?> = _detailError.asStateFlow()

    private val rawHuecasState: StateFlow<UiState<List<Hueca>>> = repository.observePublicHuecas()
        .map<List<Hueca>, UiState<List<Hueca>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing huecas", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "No se pudieron cargar las huecas."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    private val favoriteIds: StateFlow<Set<String>> = repository.observeFavoriteIds(currentUserId)
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            Log.w(TAG, "Error observing favorites", firestoreError ?: error)
            emit(emptySet())
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = emptySet()
        )

    val nearbyPromos: StateFlow<List<HuecaWithDistance>> = combine(
        rawHuecasState,
        _userLocation,
        favoriteIds
    ) { state, location, favs ->
        if (state !is UiState.Success) {
            emptyList()
        } else {
            val origin = location ?: GeoUtils.DEFAULT_URBAN_CENTER
            state.data
                .filter { it.promoActive }
                .map { hueca ->
                    val dist = GeoUtils.haversineDistanceKm(
                        origin.latitude,
                        origin.longitude,
                        hueca.latitude,
                        hueca.longitude
                    )
                    HuecaWithDistance(hueca, dist, hueca.id in favs)
                }
                .filter { it.distanceKm <= NEARBY_PROMO_RADIUS_KM }
                .sortedBy { it.distanceKm }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = emptyList()
    )

    val huecasUiState: StateFlow<UiState<List<HuecaWithDistance>>> = combine(
        rawHuecasState,
        _filters,
        _userLocation,
        favoriteIds
    ) { state, filter, location, favs ->
        when (state) {
            is UiState.Loading -> UiState.Loading
            is UiState.Error -> UiState.Error(state.message)
            is UiState.Success -> {
                val origin = location ?: GeoUtils.DEFAULT_URBAN_CENTER
                val query = filter.searchQuery.trim().lowercase()
                val enriched = state.data
                    .map { hueca ->
                        val dist = GeoUtils.haversineDistanceKm(
                            origin.latitude,
                            origin.longitude,
                            hueca.latitude,
                            hueca.longitude
                        )
                        HuecaWithDistance(
                            hueca = hueca,
                            distanceKm = dist,
                            isFavorite = hueca.id in favs
                        )
                    }
                    .filter { item ->
                        val h = item.hueca
                        val matchesQuery = query.isEmpty() ||
                            h.name.lowercase().contains(query) ||
                            h.neighborhood.lowercase().contains(query) ||
                            h.address.lowercase().contains(query) ||
                            h.description.lowercase().contains(query) ||
                            h.promoTitle.lowercase().contains(query) ||
                            (h.promoCode?.lowercase()?.contains(query) == true) ||
                            h.cuisineType.label.lowercase().contains(query)
                        val matchesCuisine = filter.selectedCuisines.isEmpty() ||
                            h.cuisineType in filter.selectedCuisines
                        val matchesPrice = filter.selectedPrices.isEmpty() ||
                            h.priceTier in filter.selectedPrices
                        val matchesRating = h.averageRating >= filter.minRating
                        val matches24h = !filter.onlyOpen24h || h.open24h
                        val matchesPromo = !filter.onlyWithPromo || h.promoActive
                        val matchesDistance = filter.maxDistanceKm == null ||
                            item.distanceKm <= filter.maxDistanceKm
                        matchesQuery && matchesCuisine && matchesPrice &&
                            matchesRating && matches24h && matchesPromo && matchesDistance
                    }
                    .sortedWith(
                        compareBy<HuecaWithDistance> { it.distanceKm }
                            .thenByDescending { it.hueca.promoActive }
                            .thenByDescending { it.hueca.averageRating }
                    )
                UiState.Success(enriched)
            }
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
        initialValue = UiState.Loading
    )

    val selectedHuecaReviews: StateFlow<UiState<List<HuecaReview>>> = _selectedHuecaId
        .flatMapLatest { huecaId ->
            if (huecaId.isNullOrBlank()) {
                flowOf(UiState.Success(emptyList()))
            } else {
                repository.observeReviews(huecaId)
                    .map<List<HuecaReview>, UiState<List<HuecaReview>>> { UiState.Success(it) }
                    .catch { error ->
                        val firestoreError = generateSequence(error) { it.cause }
                            .filterIsInstance<FirebaseFirestoreException>()
                            .firstOrNull()
                        if (firestoreError == null && error is CancellationException) throw error
                        val rootError = firestoreError ?: error
                        Log.w(TAG, "Error observing reviews", rootError)
                        emit(UiState.Error(rootError.localizedMessage ?: "Error cargando reseñas."))
                    }
            }
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    fun updateUserLocation(latitude: Double, longitude: Double) {
        _userLocation.value = GeoPoint(latitude, longitude)
    }

    fun selectHueca(huecaId: String?) {
        _selectedHuecaId.value = huecaId
    }

    fun updateSearchQuery(query: String) {
        _filters.update { it.copy(searchQuery = query) }
    }

    fun toggleCuisine(cuisine: CuisineType) {
        _filters.update { current ->
            val updated = if (cuisine in current.selectedCuisines) {
                current.selectedCuisines - cuisine
            } else {
                current.selectedCuisines + cuisine
            }
            current.copy(selectedCuisines = updated)
        }
    }

    fun togglePrice(price: PriceRange) {
        _filters.update { current ->
            val updated = if (price in current.selectedPrices) {
                current.selectedPrices - price
            } else {
                current.selectedPrices + price
            }
            current.copy(selectedPrices = updated)
        }
    }

    fun setMinRating(rating: Double) {
        _filters.update { it.copy(minRating = rating) }
    }

    fun setOnlyOpen24h(enabled: Boolean) {
        _filters.update { it.copy(onlyOpen24h = enabled) }
    }

    fun setOnlyWithPromo(enabled: Boolean) {
        _filters.update { it.copy(onlyWithPromo = enabled) }
    }

    fun setMaxDistanceKm(distanceKm: Double?) {
        _filters.update { it.copy(maxDistanceKm = distanceKm) }
    }

    fun clearFilters() {
        _filters.value = FilterState()
    }

    fun consumeFeedback() {
        _feedbackMessage.value = null
    }

    fun clearAddHuecaError() {
        _addHuecaError.value = null
    }

    fun clearDetailError() {
        _detailError.value = null
    }

    fun createHueca(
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
        photoBase64: String?,
        onSuccess: (String) -> Unit
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _addHuecaError.value = null
            val result = repository.createHueca(
                name = name,
                cuisine = cuisine,
                priceRange = priceRange,
                neighborhood = neighborhood,
                address = address,
                description = description,
                hoursText = hoursText,
                open24h = open24h,
                promoActive = promoActive,
                promoTitle = promoTitle,
                promoDiscountPercent = promoDiscountPercent,
                promoCode = promoCode,
                googleMapsLink = googleMapsLink,
                latitude = latitude,
                longitude = longitude,
                initialRating = initialRating,
                initialReviewComment = initialReviewComment,
                photoBase64 = photoBase64
            )
            _isSubmitting.value = false
            result.fold(
                onSuccess = { newId ->
                    _addHuecaError.value = null
                    _filters.value = FilterState()
                    _selectedHuecaId.value = newId
                    _feedbackMessage.value = "¡Huequita publicada en el mapa!"
                    onSuccess(newId)
                },
                onFailure = { error ->
                    _addHuecaError.value = error.localizedMessage
                        ?.takeIf { it.isNotBlank() }
                        ?: "No se pudo guardar la huequita. Verifica tu conexión e intenta nuevamente."
                }
            )
        }
    }

    fun updateHuecaPromo(
        huecaId: String,
        promoActive: Boolean,
        promoTitle: String,
        promoDiscountPercent: Int,
        promoCode: String? = null,
        onSuccess: () -> Unit
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _detailError.value = null
            val result = repository.updateHuecaPromo(
                huecaId = huecaId,
                promoActive = promoActive,
                promoTitle = promoTitle,
                promoDiscountPercent = promoDiscountPercent,
                promoCode = promoCode
            )
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    _detailError.value = null
                    _feedbackMessage.value = if (promoActive) {
                        "¡Promo de combo activada!"
                    } else {
                        "Promoción pausada."
                    }
                    onSuccess()
                },
                onFailure = { error ->
                    _detailError.value = error.localizedMessage ?: "No se pudo actualizar la promoción."
                }
            )
        }
    }

    fun addReview(
        huecaId: String,
        rating: Int,
        comment: String,
        photoBase64: String?,
        onSuccess: () -> Unit
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _detailError.value = null
            val result = repository.addReview(huecaId, rating, comment, photoBase64)
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    _detailError.value = null
                    _feedbackMessage.value = "¡Reseña compartida!"
                    onSuccess()
                },
                onFailure = { error ->
                    _detailError.value = error.localizedMessage ?: "No se pudo publicar tu reseña."
                }
            )
        }
    }

    fun toggleFavorite(huecaId: String, isCurrentlyFavorite: Boolean) {
        viewModelScope.launch {
            val result = repository.toggleFavorite(huecaId, isCurrentlyFavorite)
            result.onFailure { error ->
                val msg = error.localizedMessage ?: "Error al actualizar favoritos."
                _feedbackMessage.value = msg
                _detailError.value = msg
            }
        }
    }

    fun deleteHueca(huecaId: String, onDeleted: () -> Unit) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            _detailError.value = null
            val result = repository.deleteHueca(huecaId)
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    _detailError.value = null
                    _feedbackMessage.value = "Huequita eliminada."
                    onDeleted()
                },
                onFailure = { error ->
                    _detailError.value = error.localizedMessage ?: "No se pudo eliminar la huequita."
                }
            )
        }
    }

    fun deleteReview(huecaId: String, reviewId: String) {
        viewModelScope.launch {
            _detailError.value = null
            val result = repository.deleteReview(huecaId, reviewId)
            result.fold(
                onSuccess = { _feedbackMessage.value = "Reseña eliminada." },
                onFailure = { error ->
                    _detailError.value = error.localizedMessage ?: "No se pudo eliminar la reseña."
                }
            )
        }
    }

    fun deleteUserAccountAndData(context: android.content.Context, onDeleted: () -> Unit) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.deleteUserAccountAndData(context)
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    _feedbackMessage.value = "Tu cuenta y favoritos fueron eliminados."
                    onDeleted()
                },
                onFailure = { error ->
                    _feedbackMessage.value = error.localizedMessage ?: "No se pudo eliminar la cuenta."
                }
            )
        }
    }

    private companion object {
        const val TAG = "HuequitasVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val NEARBY_PROMO_RADIUS_KM = 5.0
    }
}
