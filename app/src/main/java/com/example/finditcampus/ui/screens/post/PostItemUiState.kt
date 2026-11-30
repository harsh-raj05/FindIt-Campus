package com.example.finditcampus.ui.screens.post

import android.net.Uri
import com.example.finditcampus.data.model.Category
import com.example.finditcampus.data.model.ItemType
import com.google.android.gms.maps.model.LatLng

data class PendingLocationCapture(
    val latitude: Double,
    val longitude: Double,
    val addressName: String,
    val accuracyMeters: Float? = null,
    val sourceLabel: String
)

data class PostItemUiState(
    val title: String = "",
    val description: String = "",
    val location: String = "",
    val contactInfo: String = "",
    val category: Category = Category.ELECTRONICS,
    val itemType: ItemType = ItemType.LOST,
    val selectedImageUri: Uri? = null,
    val uploadedImageUrl: String? = null,
    val isUploadingImage: Boolean = false,
    val isSubmitting: Boolean = false,
    val imageUploadSuccessMessage: String? = null,
    val imageUploadErrorMessage: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val confirmedLocationSource: String? = null,
    val pendingLocationCapture: PendingLocationCapture? = null,
    val isGettingLocation: Boolean = false,
    val locationErrorMessage: String? = null,
    val showMapLocationPicker: Boolean = false,
    val pickerSelectedLatLng: LatLng? = null,
    val pickerSelectedAddress: String? = null,
    val isResolvingPickerAddress: Boolean = false,
    val showPreview: Boolean = false,
    val isSubmitted: Boolean = false,
    val errorMessage: String? = null
)
