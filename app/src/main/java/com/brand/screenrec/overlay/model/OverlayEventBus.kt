package com.brand.screenrec.overlay.model

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import javax.inject.Inject
import javax.inject.Singleton

sealed interface OverlayEvent {
    data object FlashScreen : OverlayEvent
    data class ToastMessage(val message: String) : OverlayEvent
    data object OverlayPermissionRevoked : OverlayEvent
    data object CloseAllOverlays : OverlayEvent
}

@Singleton
class OverlayEventBus @Inject constructor() {
    private val _events = MutableSharedFlow<OverlayEvent>(extraBufferCapacity = 16)
    val events: SharedFlow<OverlayEvent> = _events.asSharedFlow()

    fun emit(event: OverlayEvent) {
        _events.tryEmit(event)
    }
}
