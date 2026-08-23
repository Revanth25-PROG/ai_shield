package com.aiprivacyshield.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.aiprivacyshield.app.viewmodel.PrivacyViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(viewModel: PrivacyViewModel, onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings & Privacy") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(androidx.compose.material.icons.Icons.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .padding(20.dp)
                .verticalScroll(rememberScrollState())
        ) {
            SectionTitle("Permissions this app requests")
            BulletText("Camera — used only while Privacy Mode is on, to look for a phone/camera pointed at your screen. Frames are processed on-device and immediately discarded; none are saved or uploaded.")
            BulletText("Photos (READ_MEDIA_IMAGES) — used only when you tap \"Select Photo\", so you can choose which image to protect. The app does not scan your gallery in the background.")

            Spacer(modifier = Modifier.height(20.dp))
            SectionTitle("What this app does NOT do")
            BulletText("Does not upload your photo or any camera frame to a server.")
            BulletText("Does not store camera frames to disk, ever.")
            BulletText("Does not run any network requests for the core protection features.")

            Spacer(modifier = Modifier.height(20.dp))
            SectionTitle("Demo Mode")
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Switch(
                    checked = viewModel.isDemoMode.value,
                    onCheckedChange = { viewModel.isDemoMode.value = it }
                )
                Spacer(modifier = Modifier.width(12.dp))
                Text("Drive the threat overlay from simulated events instead of the real camera model (useful if no .tflite model is bundled yet, or for a controlled pitch demo).")
            }

            Spacer(modifier = Modifier.height(20.dp))
            SectionTitle("Honest limitations")
            BulletText("FLAG_SECURE reliably blocks screenshots and screen recording of THIS app's window on-device. That part is guaranteed by Android.")
            BulletText("The external-camera detector is a best-effort deterrent based on a generic object-detection model. It cannot guarantee that a photo taken by a separate physical device is prevented — only that we try to detect and hide content quickly when one appears to be pointed at the screen.")
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleMedium)
    Spacer(modifier = Modifier.height(8.dp))
}

@Composable
private fun BulletText(text: String) {
    Row(modifier = Modifier.padding(bottom = 8.dp)) {
        Text("•  ")
        Text(text, style = MaterialTheme.typography.bodyMedium)
    }
}
