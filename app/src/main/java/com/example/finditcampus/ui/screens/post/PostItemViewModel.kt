package com.example.finditcampus.ui.screens.post

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.finditcampus.FindItCampusApplication
import com.example.finditcampus.data.model.Category
import com.example.finditcampus.data.model.Item
import com.example.finditcampus.data.model.ItemStatus
import com.example.finditcampus.data.model.ItemType
import com.example.finditcampus.data.remote.ImageKitUploader
import com.example.finditcampus.data.repository.ItemRepository
import com.example.finditcampus.data.repository.RoomItemRepository
import com.example.finditcampus.util.LocationUtils
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.gms.tasks.Task
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val MAX_ACCEPTABLE_ACCURACY_METERS = 50f
private const val MAX_LOCATION_AGE_MS = 60_000L
private const val LOCATION_REQUEST_TIMEOUT_MS = 14_000L

class PostItemViewModel(
    private val repository: ItemRepository = RoomItemRepository.getInstance(FindItCampusApplication.appContext)
) : ViewModel() {

    private val _uiState = MutableStateFlow(PostItemUiState())
    val uiState: StateFlow<PostItemUiState> = _uiState.asStateFlow()

    fun onTitleChange(title: String) {
        _uiState.update { it.copy(title = title, errorMessage = null) }
    }

    fun onDescriptionChange(description: String) {
        _uiState.update { it.copy(description = description, errorMessage = null) }
    }

    fun onLocationChange(location: String) {
        _uiState.update { it.copy(location = location, errorMessage = null) }
    }

    fun onContactInfoChange(contactInfo: String) {
        _uiState.update { it.copy(contactInfo = contactInfo, errorMessage = null) }
    }

    fun onCategoryChange(category: Category) {
        _uiState.update { it.copy(category = category) }
    }

    fun onItemTypeChange(itemType: ItemType) {
        _uiState.update { it.copy(itemType = itemType) }
    }

    fun onImageSelected(uri: Uri?) {
        _uiState.update {
            it.copy(
                selectedImageUri = uri,
                uploadedImageUrl = null,
                imageUploadSuccessMessage = null,
                imageUploadErrorMessage = null
            )
        }
    }

    fun uploadImageToImageKit(context: Context) {
        val currentState = _uiState.value
        val uri = currentState.selectedImageUri ?: return
        if (currentState.isUploadingImage || currentState.isSubmitting) return

        _uiState.update {
            it.copy(
                isUploadingImage = true,
                imageUploadSuccessMessage = null,
                imageUploadErrorMessage = null,
                errorMessage = null
            )
        }

        viewModelScope.launch {
            val result = ImageKitUploader.uploadImage(context, uri)
            result.fold(
                onSuccess = { url ->
                    _uiState.update {
                        it.copy(
                            isUploadingImage = false,
                            uploadedImageUrl = url,
                            imageUploadSuccessMessage = "Image uploaded successfully to ImageKit!",
                            imageUploadErrorMessage = null
                        )
                    }
                },
                onFailure = { error ->
                    _uiState.update {
                        it.copy(
                            isUploadingImage = false,
                            uploadedImageUrl = null,
                            imageUploadErrorMessage = error.localizedMessage ?: "Failed to upload image"
                        )
                    }
                }
            )
        }
    }

    fun onLocationPermissionDenied() {
        _uiState.update {
            it.copy(
                isGettingLocation = false,
                locationErrorMessage = "Location permission was denied. Grant permission in Settings or use \"Select on Map\" to pick a location manually."
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun fetchCurrentLocation(context: Context) {
        if (_uiState.value.isGettingLocation) return

        val hasFine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val hasCoarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!hasFine && !hasCoarse) {
            onLocationPermissionDenied()
            return
        }

        if (!LocationUtils.isLocationEnabled(context)) {
            _uiState.update {
                it.copy(
                    isGettingLocation = false,
                    locationErrorMessage = "GPS / Location Services are turned off. Turn on Location or tap \"Select on Map\" to choose manually."
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isGettingLocation = true,
                locationErrorMessage = null,
                pendingLocationCapture = null
            )
        }

        viewModelScope.launch {
            val cancellationTokenSource = CancellationTokenSource()
            try {
                val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)
                val request = CurrentLocationRequest.Builder()
                    .setPriority(Priority.PRIORITY_HIGH_ACCURACY)
                    .setMaxUpdateAgeMillis(0L)
                    .setDurationMillis(12_000L)
                    .build()

                val freshLocation: Location? = withTimeoutOrNull(LOCATION_REQUEST_TIMEOUT_MS) {
                    fusedLocationClient.getCurrentLocation(request, cancellationTokenSource.token).awaitLocationTask()
                }

                if (freshLocation == null) {
                    cancellationTokenSource.cancel()
                    _uiState.update {
                        it.copy(
                            isGettingLocation = false,
                            locationErrorMessage = "Timed out or could not get a fresh GPS fix. Try outdoors or use \"Select on Map\"."
                        )
                    }
                    return@launch
                }

                val ageMs = System.currentTimeMillis() - freshLocation.time
                if (freshLocation.time > 0 && ageMs > MAX_LOCATION_AGE_MS) {
                    _uiState.update {
                        it.copy(
                            isGettingLocation = false,
                            locationErrorMessage = "Received a stale cached location (${ageMs / 1000}s old). Please retry or use \"Select on Map\"."
                        )
                    }
                    return@launch
                }

                if (!freshLocation.hasAccuracy() || freshLocation.accuracy > MAX_ACCEPTABLE_ACCURACY_METERS) {
                    val accuracyDesc = if (freshLocation.hasAccuracy()) {
                        "${freshLocation.accuracy.toInt()}m"
                    } else {
                        "unknown"
                    }
                    _uiState.update {
                        it.copy(
                            isGettingLocation = false,
                            locationErrorMessage = "Location accuracy is $accuracyDesc (requires ${MAX_ACCEPTABLE_ACCURACY_METERS.toInt()}m or better). Please retry outdoors or use \"Select on Map\"."
                        )
                    }
                    return@launch
                }

                val addressName = LocationUtils.getAddressFromCoordinates(
                    context,
                    freshLocation.latitude,
                    freshLocation.longitude
                )

                _uiState.update {
                    it.copy(
                        isGettingLocation = false,
                        locationErrorMessage = null,
                        pendingLocationCapture = PendingLocationCapture(
                            latitude = freshLocation.latitude,
                            longitude = freshLocation.longitude,
                            addressName = addressName,
                            accuracyMeters = freshLocation.accuracy,
                            sourceLabel = "Fresh GPS (${freshLocation.accuracy.toInt()}m accuracy)"
                        )
                    )
                }
            } catch (e: Exception) {
                cancellationTokenSource.cancel()
                _uiState.update {
                    it.copy(
                        isGettingLocation = false,
                        locationErrorMessage = "Failed to fetch current location: ${e.localizedMessage ?: "Unknown error"}. You can still select a location on the map."
                    )
                }
            }
        }
    }

    fun confirmFetchedLocation() {
        val pending = _uiState.value.pendingLocationCapture ?: return
        _uiState.update {
            it.copy(
                location = pending.addressName,
                latitude = pending.latitude,
                longitude = pending.longitude,
                confirmedLocationSource = pending.sourceLabel,
                pendingLocationCapture = null,
                locationErrorMessage = null,
                errorMessage = null
            )
        }
    }

    fun discardPendingLocation() {
        _uiState.update { it.copy(pendingLocationCapture = null) }
    }

    fun clearConfirmedCoordinates() {
        _uiState.update {
            it.copy(
                latitude = null,
                longitude = null,
                confirmedLocationSource = null
            )
        }
    }

    fun openMapLocationPicker() {
        val state = _uiState.value
        val existingLatLng = if (state.latitude != null && state.longitude != null) {
            LatLng(state.latitude, state.longitude)
        } else {
            null
        }
        _uiState.update {
            it.copy(
                showMapLocationPicker = true,
                pickerSelectedLatLng = existingLatLng,
                pickerSelectedAddress = if (existingLatLng != null) state.location.ifBlank { null } else null,
                isResolvingPickerAddress = false
            )
        }
    }

    fun dismissMapLocationPicker() {
        _uiState.update {
            it.copy(
                showMapLocationPicker = false,
                isResolvingPickerAddress = false
            )
        }
    }

    fun onPickerMapTap(latLng: LatLng, context: Context) {
        _uiState.update {
            it.copy(
                pickerSelectedLatLng = latLng,
                pickerSelectedAddress = null,
                isResolvingPickerAddress = true
            )
        }
        viewModelScope.launch {
            val resolvedAddress = LocationUtils.getAddressFromCoordinates(context, latLng.latitude, latLng.longitude)
            _uiState.update { current ->
                if (current.pickerSelectedLatLng == latLng) {
                    current.copy(
                        pickerSelectedAddress = resolvedAddress,
                        isResolvingPickerAddress = false
                    )
                } else {
                    current
                }
            }
        }
    }

    fun confirmPickerLocation() {
        val state = _uiState.value
        val latLng = state.pickerSelectedLatLng ?: return
        val addressName = state.pickerSelectedAddress?.ifBlank { null }
            ?: "Pinned Location (${LocationUtils.formatCoordinates(latLng.latitude, latLng.longitude)})"

        _uiState.update {
            it.copy(
                location = addressName,
                latitude = latLng.latitude,
                longitude = latLng.longitude,
                confirmedLocationSource = "Selected on Map",
                pendingLocationCapture = null,
                locationErrorMessage = null,
                showMapLocationPicker = false,
                isResolvingPickerAddress = false,
                errorMessage = null
            )
        }
    }

    fun showPreview() {
        val state = _uiState.value
        if (state.title.isBlank() || state.description.isBlank() || state.location.isBlank() || state.contactInfo.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Please fill in all required fields before previewing") }
            return
        }
        _uiState.update { it.copy(showPreview = true, errorMessage = null) }
    }

    fun dismissPreview() {
        _uiState.update { it.copy(showPreview = false) }
    }

    fun submitPost(context: Context) {
        val state = _uiState.value
        if (state.isSubmitting || state.isUploadingImage) return

        if (state.pendingLocationCapture != null) {
            _uiState.update {
                it.copy(
                    errorMessage = "Please confirm or discard the fetched GPS location above before publishing.",
                    showPreview = false
                )
            }
            return
        }

        if (state.title.isBlank() || state.description.isBlank() || state.location.isBlank() || state.contactInfo.isBlank()) {
            _uiState.update {
                it.copy(
                    errorMessage = "Please fill in all required fields",
                    showPreview = false
                )
            }
            return
        }

        _uiState.update {
            it.copy(
                isSubmitting = true,
                errorMessage = null,
                imageUploadErrorMessage = null
            )
        }

        viewModelScope.launch {
            try {
                var verifiedImageUrl = state.uploadedImageUrl?.takeIf { it.startsWith("http") }

                // Auto-upload selected image if not uploaded yet
                if (state.selectedImageUri != null && verifiedImageUrl == null) {
                    _uiState.update { it.copy(isUploadingImage = true) }
                    val uploadResult = ImageKitUploader.uploadImage(context, state.selectedImageUri)

                    if (uploadResult.isFailure) {
                        val err = uploadResult.exceptionOrNull()?.localizedMessage ?: "Failed to upload image"
                        val message = "Image upload failed: $err"
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                isUploadingImage = false,
                                imageUploadErrorMessage = message,
                                errorMessage = message,
                                showPreview = false
                            )
                        }
                        return@launch
                    }

                    verifiedImageUrl = uploadResult.getOrNull()?.takeIf { it.startsWith("http") }
                    if (verifiedImageUrl == null) {
                        val message = "Image upload did not return a valid URL"
                        _uiState.update {
                            it.copy(
                                isSubmitting = false,
                                isUploadingImage = false,
                                imageUploadErrorMessage = message,
                                errorMessage = message,
                                showPreview = false
                            )
                        }
                        return@launch
                    }

                    _uiState.update {
                        it.copy(
                            isUploadingImage = false,
                            uploadedImageUrl = verifiedImageUrl,
                            imageUploadSuccessMessage = "Image uploaded successfully to ImageKit!"
                        )
                    }
                }

                val dateFormat = SimpleDateFormat("yyyy-MM-dd", Locale.getDefault())
                val currentDate = dateFormat.format(Date())

                val newItem = Item(
                    id = "",
                    title = state.title.trim(),
                    description = state.description.trim(),
                    category = state.category,
                    type = state.itemType,
                    locationName = state.location.trim(),
                    date = currentDate,
                    contactInfo = state.contactInfo.trim(),
                    status = ItemStatus.ACTIVE,
                    isMyPost = true,
                    imageUrl = verifiedImageUrl,
                    latitude = state.latitude,
                    longitude = state.longitude
                )

                repository.addItem(newItem)
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        isUploadingImage = false,
                        showPreview = false,
                        isSubmitted = true
                    )
                }
            } catch (e: Exception) {
                val message = e.localizedMessage ?: "Failed to publish post"
                _uiState.update {
                    it.copy(
                        isSubmitting = false,
                        isUploadingImage = false,
                        showPreview = false,
                        errorMessage = "Could not publish post: $message"
                    )
                }
            }
        }
    }

    fun resetSubmission() {
        _uiState.value = PostItemUiState()
    }
}

private suspend fun <T> Task<T>.awaitLocationTask(): T? = suspendCancellableCoroutine { continuation ->
    addOnCompleteListener { task ->
        if (continuation.isActive) {
            if (task.isSuccessful) {
                continuation.resume(task.result)
            } else {
                continuation.resumeWithException(task.exception ?: Exception("Location task failed"))
            }
        }
    }
}
