package com.example.finditcampus.ui.screens.map

import com.example.finditcampus.data.model.Item
import com.google.android.gms.maps.model.LatLng

data class MapUiState(
    val mapSearchQuery: String = "",
    val items: List<Item> = emptyList(),
    val userLocation: LatLng? = null,
    val selectedLocation: LatLng? = null,
    val selectedLocationName: String? = null,
    val selectedItem: Item? = null,
    val isPermissionGranted: Boolean = false,
    val isLoading: Boolean = false
)
