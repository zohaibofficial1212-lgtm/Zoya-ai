package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.auth.BiometricHelper
import com.example.ui.components.ZoyaHudCard
import com.example.ui.components.ZoyaStatusBadge
import com.example.ui.viewmodel.ZoyaViewModel

@Composable
fun PermissionsPrivacyScreen(viewModel: ZoyaViewModel) {
    val context = LocalContext.current
    var refreshTick by remember { mutableIntStateOf(0) }

    val multiPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        refreshTick++
    }

    val micGranted = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
    }
    val camGranted = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    }
    val locGranted = remember(refreshTick) {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
    }
    val overlayGranted = remember(refreshTick) { Settings.canDrawOverlays(context) }
    val accessGranted = remember(refreshTick) { viewModel.automationEngine.isAccessibilityGranted() }
    val notifListenerGranted = remember(refreshTick) { viewModel.automationEngine.isNotificationAccessGranted() }
    val bioReady = remember { BiometricHelper.isBiometricAvailable(context) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("PERMISSIONS & PRIVACY", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)

            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Security, contentDescription = "Zero Hidden Recording", tint = MaterialTheme.colorScheme.tertiary)
                    Text("Privacy & Transparency Guarantee", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "• Zero hidden audio or video recording — camera & mic activate only on explicit user action with visible indicators.\n" +
                        "• Never bypasses Android permissions, system dialogs, or app sandboxes.\n" +
                        "• Personal Gemini API keys are stored AES-256 encrypted locally via Android Keystore (never uploaded to Firestore).\n" +
                        "• Hand gestures are shortcuts only and never replace secure BiometricPrompt authentication.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            PermissionStatusRow("Microphone (Urdu Voice STT)", micGranted) {
                multiPermLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
            }
            PermissionStatusRow("Camera (Vision AI & Gestures)", camGranted) {
                multiPermLauncher.launch(arrayOf(Manifest.permission.CAMERA))
            }
            PermissionStatusRow("Approximate Location (Weather)", locGranted) {
                multiPermLauncher.launch(arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION))
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val postNotif = ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                    PackageManager.PERMISSION_GRANTED
                PermissionStatusRow("Post Notifications (Floating Orb)", postNotif) {
                    multiPermLauncher.launch(arrayOf(Manifest.permission.POST_NOTIFICATIONS))
                }
            }
            PermissionStatusRow("Display Over Other Apps (Floating Bubble)", overlayGranted) {
                context.startActivity(viewModel.automationEngine.openOverlaySettingsIntent())
            }
            PermissionStatusRow("Accessibility Service (Global Actions)", accessGranted) {
                context.startActivity(viewModel.automationEngine.openAccessibilitySettingsIntent())
            }
            PermissionStatusRow("Notification Listener (Read Alerts)", notifListenerGranted) {
                context.startActivity(viewModel.automationEngine.openNotificationAccessIntent())
            }
            PermissionStatusRow("Device Biometrics Available", bioReady) {
                context.startActivity(viewModel.automationEngine.openAppPermissionSettingsIntent())
            }

            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Text("Data Deletion Controls", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.clearAllHistory() },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("privacy_clear_history_button")
                    ) {
                        Text("Clear History")
                    }
                    OutlinedButton(
                        onClick = { viewModel.clearAllMemories() },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Clear Memory")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { viewModel.clearAllAutomations() },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Clear Automation Logs")
                    }
                    OutlinedButton(
                        onClick = { viewModel.clearOfflineCache() },
                        modifier = Modifier.weight(1f).height(48.dp)
                    ) {
                        Text("Clear Local Cache")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { viewModel.removeGeminiApiKey() },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Wipe Saved Gemini API Key")
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusRow(
    title: String,
    granted: Boolean,
    onAction: () -> Unit
) {
    ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(4.dp))
                ZoyaStatusBadge(label = if (granted) "GRANTED" else "NOT GRANTED", active = granted)
            }
            Button(
                onClick = onAction,
                modifier = Modifier.height(48.dp)
            ) {
                Text(if (granted) "Manage" else "Grant")
            }
        }
    }
}
