package com.example.ui.screens

import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.horizontalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import com.example.ai.AiProviderMode
import com.example.auth.BiometricHelper
import com.example.auth.signOutUser
import com.example.data.model.AutomationActionType
import com.example.data.model.UiState
import com.example.data.model.ZoyaLanguage
import com.example.service.ZoyaFloatingService
import com.example.ui.components.ZoyaHudCard
import com.example.ui.components.ZoyaStatusBadge
import com.example.ui.viewmodel.ZoyaViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

@Composable
fun SettingsScreen(
    viewModel: ZoyaViewModel,
    onSignedOut: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val voices by viewModel.voiceEngine.availableVoices.collectAsStateWithLifecycle()
    val hasUrduPack by viewModel.voiceEngine.hasUrduVoicePack.collectAsStateWithLifecycle()
    val forceOffline by viewModel.forceOfflineMode.collectAsStateWithLifecycle()
    val isBubbleRunning by ZoyaFloatingService.isRunning.collectAsStateWithLifecycle()
    val apiKeyState by viewModel.apiKeyState.collectAsStateWithLifecycle()
    val isValidatingKey by viewModel.isValidatingKey.collectAsStateWithLifecycle()
    val keyStatusMsg by viewModel.keyStatusMessage.collectAsStateWithLifecycle()

    val profile = (profileState as? UiState.Success)?.data
    val currentUser = Firebase.auth.currentUser

    var voiceMenuOpen by remember { mutableStateOf(false) }
    var langMenuOpen by remember { mutableStateOf(false) }
    var modelMenuOpen by remember { mutableStateOf(false) }
    var apiKeyInput by remember { mutableStateOf("") }
    var showApiKey by remember { mutableStateOf(false) }

    val currentLang = ZoyaLanguage.fromRaw(profile?.preferredLanguage)
    val speed = (profile?.voiceSpeed ?: 1.0).toFloat()
    val pitch = (profile?.voicePitch ?: 1.05).toFloat()
    val darkTheme = profile?.darkThemeEnabled ?: true
    val biometricEnabled = profile?.biometricLockEnabled ?: false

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
            Text("ACCOUNT & SETTINGS", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)

            // Account Card
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Text(currentUser?.displayName ?: profile?.displayName ?: "Zoya Commander", style = MaterialTheme.typography.titleLarge)
                Text(currentUser?.email ?: "Signed in with Google", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedButton(
                    onClick = {
                        viewModel.automationEngine.stopFloatingBubble()
                        signOutUser(credentialManager, scope, onSignedOut)
                    },
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("sign_out_button")
                ) {
                    Text("Sign Out")
                }
            }

            // Pakistani Urdu Voice Settings
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Text("Pakistani Urdu & Multilingual Voice", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))

                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { langMenuOpen = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Language: ${currentLang.displayLabel}")
                    }
                    DropdownMenu(expanded = langMenuOpen, onDismissRequest = { langMenuOpen = false }) {
                        ZoyaLanguage.entries.forEach { lang ->
                            DropdownMenuItem(
                                text = { Text(lang.displayLabel) },
                                onClick = {
                                    langMenuOpen = false
                                    viewModel.updateProfileSettings(preferredLanguage = lang)
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth()) {
                    val selectedLabel = voices.firstOrNull { it.id == profile?.voiceName }?.displayName
                        ?: voices.firstOrNull()?.displayName
                        ?: "System Default Voice"
                    OutlinedButton(
                        onClick = {
                            viewModel.voiceEngine.refreshVoices()
                            voiceMenuOpen = true
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Voice: $selectedLabel", maxLines = 1)
                    }
                    DropdownMenu(expanded = voiceMenuOpen, onDismissRequest = { voiceMenuOpen = false }) {
                        voices.take(15).forEach { v ->
                            DropdownMenuItem(
                                text = { Text("${v.displayName} [${v.localeTag}]") },
                                onClick = {
                                    voiceMenuOpen = false
                                    viewModel.updateProfileSettings(voiceName = v.id)
                                }
                            )
                        }
                    }
                }

                if (!hasUrduPack) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tip: Install free Google Urdu (ur-PK) voice data in Android TTS Settings for the most natural Pakistani Urdu voice.",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                    OutlinedButton(
                        onClick = { context.startActivity(viewModel.voiceEngine.openSystemTtsSettings()) },
                        modifier = Modifier.padding(top = 4.dp).height(48.dp)
                    ) {
                        Text("Open Android TTS Voice Settings")
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Text("Speaking Speed: ${String.format("%.2f", speed)}x", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = speed,
                    onValueChange = { viewModel.updateProfileSettings(voiceSpeed = it.toDouble()) },
                    valueRange = 0.7f..1.6f
                )

                Text("Voice Pitch: ${String.format("%.2f", pitch)}x", style = MaterialTheme.typography.labelLarge)
                Slider(
                    value = pitch,
                    onValueChange = { viewModel.updateProfileSettings(voicePitch = it.toDouble()) },
                    valueRange = 0.8f..1.3f
                )

                Button(
                    onClick = {
                        viewModel.voiceEngine.speak(
                            "Main bilkul theek hoon! Aaj aapki kya madad kar sakti hoon?",
                            currentLang
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("test_urdu_voice_button")
                ) {
                    Text("Test Zoya's Natural Urdu Voice")
                }
            }

            // Appearance, Floating Bubble, Security & Offline Mode
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Text("Interface, Security & AI Mode", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))

                SettingSwitchRow(
                    title = "Dark Futuristic Theme",
                    subtitle = "Black & deep navy HUD with electric cyan glow",
                    checked = darkTheme,
                    onCheckedChange = { viewModel.updateProfileSettings(darkThemeEnabled = it) }
                )

                SettingSwitchRow(
                    title = "Biometric App Lock",
                    subtitle = if (BiometricHelper.isBiometricAvailable(context)) {
                        "Require fingerprint, face, or device PIN on launch"
                    } else {
                        "Device biometrics/PIN not enrolled on this device"
                    },
                    checked = biometricEnabled,
                    onCheckedChange = { viewModel.updateProfileSettings(biometricLockEnabled = it) }
                )

                SettingSwitchRow(
                    title = "Offline Basic Assistant Mode",
                    subtitle = "Use local Urdu/English rule engine without cloud AI",
                    checked = forceOffline,
                    onCheckedChange = { viewModel.setForceOfflineMode(it) }
                )

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Floating Assistant Orb", style = MaterialTheme.typography.titleMedium)
                        Text("Always-available Zoya bubble over other apps", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalButton(
                        onClick = {
                            if (isBubbleRunning) {
                                viewModel.automationEngine.stopFloatingBubble()
                            } else if (!Settings.canDrawOverlays(context)) {
                                context.startActivity(viewModel.automationEngine.openOverlaySettingsIntent())
                            } else {
                                viewModel.automationEngine.startFloatingBubble()
                            }
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text(if (isBubbleRunning) "Stop" else "Enable")
                    }
                }
            }

            // Free Gemini API Key System & Hybrid Provider Control
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Key,
                            contentDescription = "Gemini API Key",
                            tint = MaterialTheme.colorScheme.primary
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Free Gemini API Key System",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    ZoyaStatusBadge(
                        label = if (apiKeyState.hasSavedKey) "KEY SAVED" else "NO KEY",
                        active = apiKeyState.hasSavedKey
                    )
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "Use Zoya's built-in keyless Firebase AI free tier OR paste your own 100% free Gemini API key from Google AI Studio (stored AES-256 encrypted on device). Free-tier keys need no credit card and include generous daily/minute request quotas.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(10.dp))
                Text("AI Provider Mode", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AiProviderMode.entries.forEach { mode ->
                        FilterChip(
                            selected = apiKeyState.providerMode == mode,
                            onClick = { viewModel.setAiProviderMode(mode) },
                            label = { Text(mode.title) },
                            modifier = Modifier.testTag("provider_mode_${mode.name.lowercase()}")
                        )
                    }
                }
                Text(
                    text = apiKeyState.providerMode.description,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.tertiary
                )

                Spacer(modifier = Modifier.height(10.dp))
                if (apiKeyState.hasSavedKey) {
                    Text(
                        text = "Active Encrypted Key: ${apiKeyState.maskedKey}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                }

                OutlinedTextField(
                    value = apiKeyInput,
                    onValueChange = { apiKeyInput = it },
                    label = { Text("Google AI Studio Free Gemini API Key") },
                    placeholder = { Text("Paste AIza... key here") },
                    singleLine = true,
                    visualTransformation = if (showApiKey) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showApiKey = !showApiKey }) {
                            Icon(
                                imageVector = if (showApiKey) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = if (showApiKey) "Hide key" else "Show key"
                            )
                        }
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("gemini_api_key_input")
                )

                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { viewModel.verifyAndSaveGeminiApiKey(apiKeyInput) },
                        enabled = !isValidatingKey && apiKeyInput.isNotBlank(),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("save_gemini_key_button")
                    ) {
                        if (isValidatingKey) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Verifying...")
                        } else {
                            Text("Verify & Save Key")
                        }
                    }
                    if (apiKeyState.hasSavedKey) {
                        OutlinedButton(
                            onClick = {
                                viewModel.removeGeminiApiKey()
                                apiKeyInput = ""
                            },
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("clear_gemini_key_button")
                        ) {
                            Text("Remove")
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { modelMenuOpen = true },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Free-Tier Model: ${apiKeyState.customModelId}", maxLines = 1)
                    }
                    DropdownMenu(expanded = modelMenuOpen, onDismissRequest = { modelMenuOpen = false }) {
                        apiKeyState.discoveredModels.forEach { modelId ->
                            DropdownMenuItem(
                                text = { Text(modelId) },
                                onClick = {
                                    modelMenuOpen = false
                                    viewModel.setCustomGeminiModel(modelId)
                                }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        viewModel.runQuickAutomation(
                            title = "Get Free Gemini API Key",
                            type = AutomationActionType.WEB,
                            payload = "https://aistudio.google.com/apikey"
                        )
                    },
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Open Google AI Studio", modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Get Free Gemini API Key (Google AI Studio)")
                }

                if (!keyStatusMsg.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = keyStatusMsg.orEmpty(),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
