package com.aiprivacyshield.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import coil.compose.rememberAsyncImagePainter
import com.aiprivacyshield.app.camera.ThreatState
import com.aiprivacyshield.app.ui.components.ThreatOverlay
import com.aiprivacyshield.app.viewmodel.PrivacyViewModel

/**
 * A reliable, no-real-camera-needed walkthrough of the detect -> hide -> restore
 * flow, meant for pitches/demos where you don't want to depend on lighting,
 * having a second phone handy, or model accuracy in the room.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DemoScreen(viewModel: PrivacyViewModel, onBack: () -> Unit) {
    val photoUri by viewModel.selectedPhotoUri
    val threatState by viewModel.threatState

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Demo Mode") },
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
                .fillMaxSize()
                .padding(padding)
                .padding(20.dp)
        ) {
            Text(
                "Walk through the full protection flow without needing real camera conditions in the room.",
                style = MaterialTheme.typography.bodyMedium
            )
            Spacer(modifier = Modifier.height(16.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                if (photoUri != null) {
                    Image(
                        painter = rememberAsyncImagePainter(photoUri),
                        contentDescription = "Demo photo",
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Fit
                    )
                } else {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Select a photo on the Home screen first")
                    }
                }
                ThreatOverlay(visible = threatState.isThreatDetected)
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        viewModel.updateThreatState(
                            ThreatState(true, emptyList(), System.currentTimeMillis())
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Simulate Camera Threat")
                }
                Spacer(modifier = Modifier.width(12.dp))
                OutlinedButton(
                    onClick = {
                        viewModel.updateThreatState(
                            ThreatState(false, emptyList(), System.currentTimeMillis())
                        )
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Clear Threat")
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
            Text(
                "Suggested pitch script: \"Here's a private photo. Now watch what happens when I simulate someone pointing a phone at the screen\" → tap Simulate → \"the content is hidden immediately and a warning appears\" → tap Clear → \"and it's restored the moment the threat is gone.\"",
                style = MaterialTheme.typography.bodySmall
            )
        }
    }
}
