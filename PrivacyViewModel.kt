package com.aiprivacyshield.app.viewmodel

import android.net.Uri
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.ViewModel
import com.aiprivacyshield.app.camera.ThreatState

class PrivacyViewModel : ViewModel() {

    // Currently selected photo (nothing is ever copied off-device or uploaded)
    var selectedPhotoUri = mutableStateOf<Uri?>(null)
        private set

    // Whether the protected viewer + camera-threat monitoring is active
    var isProtectionEnabled = mutableStateOf(false)
        private set

    // Latest threat state from the on-device detector
    var threatState = mutableStateOf(ThreatState(false, emptyList(), 0L))
        private set

    // Demo mode toggle, surfaced in Settings and the Demo screen
    var isDemoMode = mutableStateOf(false)

    fun selectPhoto(uri: Uri) {
        selectedPhotoUri.value = uri
    }

    fun setProtectionEnabled(enabled: Boolean) {
        isProtectionEnabled.value = enabled
        if (!enabled) {
            threatState.value = ThreatState(false, emptyList(), 0L)
        }
    }

    fun updateThreatState(state: ThreatState) {
        threatState.value = state
    }
}
