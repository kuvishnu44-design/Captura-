package com.brand.screenrec.recorder.engine

import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Shares safe, immutable preview copies of active Facecam frames with the floating preview
 * overlay when SYSTEM_ALERT_WINDOW is granted, preventing camera-busy contention between
 * the offscreen GL pipeline and overlay UI.
 */
@Singleton
class FacecamLiveFrameBridge @Inject constructor() {

    private val _previewFrame = MutableStateFlow<Bitmap?>(null)
    val previewFrame: StateFlow<Bitmap?> = _previewFrame.asStateFlow()

    @Volatile
    private var lastPublishMs = 0L

    fun publishFrameIfDue(sourceBitmap: Bitmap) {
        val now = System.currentTimeMillis()
        if (now - lastPublishMs < PREVIEW_INTERVAL_MS) return
        lastPublishMs = now
        val copy = runCatching {
            val w = sourceBitmap.width.coerceAtMost(240)
            val h = sourceBitmap.height.coerceAtMost(240)
            Bitmap.createScaledBitmap(sourceBitmap, w, h, true)
        }.getOrNull() ?: return
        _previewFrame.value = copy
    }

    fun clear() {
        lastPublishMs = 0L
        _previewFrame.value = null
    }

    private companion object {
        const val PREVIEW_INTERVAL_MS = 42L // ~24 fps for UI preview
    }
}
