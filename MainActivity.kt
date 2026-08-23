package com.aiprivacyshield.app

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.aiprivacyshield.app.ui.DemoScreen
import com.aiprivacyshield.app.ui.HomeScreen
import com.aiprivacyshield.app.ui.ProtectedViewerScreen
import com.aiprivacyshield.app.ui.SettingsScreen
import com.aiprivacyshield.app.viewmodel.PrivacyViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.google.accompanist.permissions.shouldShowRationale

class MainActivity : ComponentActivity() {

    private val viewModel: PrivacyViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                Surface {
                    PrivacyShieldApp(viewModel)
                }
            }
        }
    }
}

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun PrivacyShieldApp(viewModel: PrivacyViewModel) {
    val navController = rememberNavController()
    val cameraPermissionState = rememberPermissionState(Manifest.permission.CAMERA)

    if (!cameraPermissionState.status.isGranted) {
        CameraPermissionGate(
            shouldShowRationale = cameraPermissionState.status.shouldShowRationale,
            onRequestPermission = { cameraPermissionState.launchPermissionRequest() }
        )
        return
    }

    NavHost(navController = navController, startDestination = "home") {
        composable("home") {
            HomeScreen(
                viewModel = viewModel,
                onOpenProtectedViewer = { navController.navigate("viewer") },
                onOpenSettings = { navController.navigate("settings") },
                onOpenDemo = { navController.navigate("demo") }
            )
        }
        composable("viewer") {
            val uri = viewModel.selectedPhotoUri.value
            if (uri != null) {
                ProtectedViewerScreen(photoUri = uri, viewModel = viewModel)
            }
        }
        composable("settings") {
            SettingsScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
        composable("demo") {
            DemoScreen(viewModel = viewModel, onBack = { navController.popBackStack() })
        }
    }
}

@Composable
private fun CameraPermissionGate(
    shouldShowRationale: Boolean,
    onRequestPermission: () -> Unit
) {
    Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (shouldShowRationale)
                    "AI Privacy Shield needs the camera to detect when another camera is pointed at a protected photo. No frames are ever saved or uploaded."
                else
                    "This app needs camera access to power its live external-camera threat detection.",
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Button(onClick = onRequestPermission) {
                Text("Grant Camera Permission")
            }
        }
    }
}
