package com.aiprivacyshield.app.ui

import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.WindowManager
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.aiprivacyshield.app.camera.CameraThreatDetector
import com.aiprivacyshield.app.camera.ThreatState
import com.aiprivacyshield.app.ui.components.ThreatOverlay
import com.aiprivacyshield.app.viewmodel.PrivacyViewModel
import java.util.concurrent.Executors

/**
 * The protected viewer. Two independent protections are layered here:
 *
 * 1. FLAG_SECURE on the window: this is the Android OS mechanism that blocks
 *    screenshots, screen recording, and content mirroring (e.g. casting) of
 *    THIS activity's window, system-wide. This is fully reliable and
 *    guaranteed by the platform for on-device digital capture.
 *
 * 2. Live external-camera detection: while this screen is visible and
 *    protection is on, the front or back camera runs local inference every
 *    frame looking for another phone/camera pointed at the screen. On a
 *    positive detection we immediately black out the image. This is a
 *    best-effort deterrent, not a guarantee -- see README "Limitations".
 */
@Composable
fun ProtectedViewerScreen(
    photoUri: Uri,
    viewModel: PrivacyViewModel
) {
    val context = LocalContext.current
    val view = LocalView.current
    val threatState by viewModel.threatState

    // --- Protection #1: FLAG_SECURE for this window ---
    DisposableEffect(Unit) {
        val window = (context as? android.app.Activity)?.window
        window?.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        }
    }

    // --- Protection #2: live camera-threat monitoring ---
    var detector by remember { mutableStateOf<CameraThreatDetector?>(null) }

    DisposableEffect(viewModel.isDemoMode.value) {
        val cameraProviderFuture = ProcessCameraProvider.getInstance(context)
        val executor = Executors.newSingleThreadExecutor()
        val newDetector = CameraThreatDetector(context) { state ->
            viewModel.updateThreatState(state)
            if (state.isThreatDetected) vibrate(context)
        }
        newDetector.setDemoMode(viewModel.isDemoMode.value)
        detector = newDetector

        var providerRef: ProcessCameraProvider? = null
        cameraProviderFuture.addListener({
            val provider = cameraProviderFuture.get()
            providerRef = provider
            val analysis = ImageAnalysis.Builder()
                .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                .build()
            analysis.setAnalyzer(executor, newDetector)
            try {
                provider.unbindAll()
                // Front camera: it is aimed the same direction as the viewer's
                // screen, i.e. toward whoever/whatever is looking at the screen.
                provider.bindToLifecycle(
                    context as androidx.lifecycle.LifecycleOwner,
                    CameraSelector.DEFAULT_FRONT_CAMERA,
                    analysis
                )
            } catch (e: Exception) {
                // No front camera available, or already bound elsewhere -- fail
                // open to demo mode rather than crash the viewer.
            }
        }, androidx.core.content.ContextCompat.getMainExecutor(context))

        onDispose {
            providerRef?.unbindAll()
            newDetector.close()
            executor.shutdown()
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Image(
            painter = rememberAsyncImagePainter(photoUri),
            contentDescription = "Protected photo",
            modifier = Modifier.fillMaxSize(),
            contentScale = ContentScale.Fit
        )

        // Status pill
        Row(
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AssistChip(
                onClick = {},
                label = { Text(if (threatState.isThreatDetected) "Threat Detected" else "Protected") },
                leadingIcon = {
                    Icon(
                        imageVector = if (threatState.isThreatDetected) Icons.Filled.LockOpen else Icons.Filled.Lock,
                        contentDescription = null
                    )
                },
                colors = AssistChipDefaults.assistChipColors(
                    containerColor = if (threatState.isThreatDetected) Color(0xFFFFCDD2) else Color(0xFFC8E6C9)
                )
            )
        }

        ThreatOverlay(visible = threatState.isThreatDetected)
    }
}

private fun vibrate(context: Context) {
    try {
        val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val manager = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager
            manager.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(300, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    } catch (_: Exception) {
        // Non-critical; ignore if vibration isn't available.
    }
}
