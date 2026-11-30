package com.example.finditcampus.ui.screens.map

import android.annotation.SuppressLint
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.finditcampus.FindItCampusApplication
import com.example.finditcampus.data.model.Item
import com.example.finditcampus.data.model.ItemStatus
import com.example.finditcampus.data.repository.ItemRepository
import com.example.finditcampus.data.repository.RoomItemRepository
import com.example.finditcampus.util.LocationUtils
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlin.math.abs

val CAMPUS_CENTER = LatLng(31.2536, 75.7037)

class MapViewModel(
    private val repository: ItemRepository = RoomItemRepository.getInstance(FindItCampusApplication.appContext)
) : ViewModel() {

    private val _mapSearchQuery = MutableStateFlow("")
    private val _userLocation = MutableStateFlow<LatLng?>(null)
    private val _selectedLocation = MutableStateFlow<LatLng?>(null)
    private val _selectedLocationName = MutableStateFlow<String?>(null)
    private val _selectedItem = MutableStateFlow<Item?>(null)
    private val _isPermissionGranted = MutableStateFlow(false)

    @Suppress("UNCHECKED_CAST")
    val uiState: StateFlow<MapUiState> = combine(
        repository.getItems(),
        _mapSearchQuery,
        _userLocation,
        _selectedLocation,
        _selectedLocationName,
        _selectedItem,
        _isPermissionGranted
    ) { flows: Array<Any?> ->
        val allItems = flows[0] as List<Item>
        val query = flows[1] as? String ?: ""
        val userLoc = flows[2] as? LatLng
        val selLoc = flows[3] as? LatLng
        val selLocName = flows[4] as? String
        val selItem = flows[5] as? Item
        val permGranted = flows[6] as? Boolean ?: false

        val filteredItems = allItems.filter { item ->
            item.status == ItemStatus.ACTIVE &&
                LocationUtils.isValidCoordinates(item.latitude, item.longitude) &&
                (query.isBlank() ||
                    item.locationName.contains(query, ignoreCase = true) ||
                    item.title.contains(query, ignoreCase = true) ||
                    item.description.contains(query, ignoreCase = true) ||
                    item.category.displayName.contains(query, ignoreCase = true))
        }

        // Keep selectedItem synced with latest Room data (or clear if deleted/recovered)
        val currentSelected = selItem?.let { current ->
            filteredItems.find { it.id == current.id }
        }

        MapUiState(
            mapSearchQuery = query,
            items = filteredItems,
            userLocation = userLoc,
            selectedLocation = selLoc,
            selectedLocationName = selLocName,
            selectedItem = currentSelected,
            isPermissionGranted = permGranted
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MapUiState()
    )

    fun onMapSearchQueryChange(query: String) {
        _mapSearchQuery.value = query
    }

    fun selectItemById(itemId: String) {
        viewModelScope.launch {
            val item = repository.getItemById(itemId).firstOrNull()
            if (item != null && item.latitude != null && item.longitude != null) {
                _selectedItem.value = item
                _selectedLocation.value = LatLng(item.latitude, item.longitude)
                _selectedLocationName.value = item.locationName
            }
        }
    }

    fun onPermissionResult(granted: Boolean, context: Context) {
        _isPermissionGranted.value = granted
        if (granted) {
            fetchUserLocation(context)
        }
    }

    @SuppressLint("MissingPermission")
    fun fetchUserLocation(context: Context) {
        val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
        val cancellationTokenSource = CancellationTokenSource()

        fusedLocationClient.getCurrentLocation(
            Priority.PRIORITY_HIGH_ACCURACY,
            cancellationTokenSource.token
        ).addOnSuccessListener { location ->
            if (location != null) {
                val userLatLng = LatLng(location.latitude, location.longitude)
                if (isNearCampus(userLatLng)) {
                    _userLocation.value = userLatLng
                } else {
                    _userLocation.value = CAMPUS_CENTER
                }
            } else {
                _userLocation.value = CAMPUS_CENTER
            }
        }.addOnFailureListener {
            _userLocation.value = CAMPUS_CENTER
        }
    }

    private fun isNearCampus(latLng: LatLng): Boolean {
        val latDiff = abs(latLng.latitude - CAMPUS_CENTER.latitude)
        val lngDiff = abs(latLng.longitude - CAMPUS_CENTER.longitude)
        return latDiff < 1.0 && lngDiff < 1.0
    }

    fun onMapClick(latLng: LatLng, context: Context) {
        _selectedLocation.value = latLng
        _selectedItem.value = null
        viewModelScope.launch {
            val addressName = LocationUtils.getAddressFromCoordinates(context, latLng.latitude, latLng.longitude)
            _selectedLocationName.value = addressName
        }
    }

    fun onMarkerClick(item: Item) {
        _selectedItem.value = item
    }

    fun clearSelectedItem() {
        _selectedItem.value = null
    }
}
