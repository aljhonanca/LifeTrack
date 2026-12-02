package com.example.services

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class TrackingStatus(val label: String) {
    STOPPED("Stopped"),
    ACTIVE("Tracking Active"),
    PAUSED("Paused")
}

data class LiveLocationState(
    val status: TrackingStatus = TrackingStatus.STOPPED,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val address: String = "",
    val accuracy: Float = 0f,
    val speed: Float = 0f,
    val updatedAtMs: Long = 0L
)

object TrackingStateHolder {
    private val _state = MutableStateFlow(LiveLocationState())
    val state: StateFlow<LiveLocationState> = _state.asStateFlow()

    fun updateStatus(status: TrackingStatus) {
        _state.value = _state.value.copy(status = status)
    }

    fun updateLocation(
        latitude: Double,
        longitude: Double,
        address: String,
        accuracy: Float,
        speed: Float,
        updatedAtMs: Long
    ) {
        _state.value = _state.value.copy(
            latitude = latitude,
            longitude = longitude,
            address = address,
            accuracy = accuracy,
            speed = speed,
            updatedAtMs = updatedAtMs
        )
    }
}
