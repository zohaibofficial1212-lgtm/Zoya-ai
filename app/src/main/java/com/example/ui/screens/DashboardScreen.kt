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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.BubbleChart
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AutomationActionType
import com.example.data.model.SmartReminder
import com.example.data.model.UiState
import com.example.service.ZoyaFloatingService
import com.example.ui.components.ZoyaAnimatedCore
import com.example.ui.components.ZoyaHudCard
import com.example.ui.components.ZoyaStatusBadge
import com.example.ui.state.ZoyaTab
import com.example.ui.viewmodel.ZoyaViewModel

@Composable
fun DashboardScreen(
    viewModel: ZoyaViewModel,
    onNavigateTab: (ZoyaTab) -> Unit
) {
    val context = LocalContext.current
    val profileState by viewModel.userProfileState.collectAsStateWithLifecycle()
    val extras by viewModel.dashboardExtras.collectAsStateWithLifecycle()
    val remindersState by viewModel.remindersState.collectAsStateWithLifecycle()
    val isSpeaking by viewModel.voiceEngine.isSpeaking.collectAsStateWithLifecycle()
    val isListening by viewModel.voiceEngine.isListening.collectAsStateWithLifecycle()
    val isThinking by viewModel.isThinking.collectAsStateWithLifecycle()
    val audioLevel by viewModel.voiceEngine.waveformLevel.collectAsStateWithLifecycle()
    val forceOffline by viewModel.forceOfflineMode.collectAsStateWithLifecycle()
    val isBubbleRunning by ZoyaFloatingService.isRunning.collectAsStateWithLifecycle()
    val apiKeyState by viewModel.apiKeyState.collectAsStateWithLifecycle()

    var searchQuery by remember { mutableStateOf("") }

    val hasLocation = remember {
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
    }

    val locationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        viewModel.refreshWeather(granted)
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startVoiceListening { onNavigateTab(ZoyaTab.VOICE) }
        }
    }

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && Settings.canDrawOverlays(context)) {
            viewModel.automationEngine.startFloatingBubble()
        }
    }

    LaunchedEffect(Unit) {
        viewModel.refreshDeviceTelemetryAndApps()
        viewModel.refreshWeather(hasLocation)
    }

    val profile = (profileState as? UiState.Success)?.data
    val language = viewModel.currentLanguage()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier.widthIn(max = 720.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Header + Status Badges
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "ZOYA CORE",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Assalam-o-Alaikum, ${profile?.displayName ?: "Commander"}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                val statusBadgeText = when {
                    forceOffline || !extras.telemetry.isOnline -> "OFFLINE MODE"
                    else -> apiKeyState.providerMode.badgeLabel
                }
                ZoyaStatusBadge(
                    label = statusBadgeText,
                    active = !(forceOffline || !extras.telemetry.isOnline)
                )
            }

            // Hero Animated Holographic Core
            ZoyaHudCard(
                modifier = Modifier.fillMaxWidth(),
                onClick = { onNavigateTab(ZoyaTab.VOICE) }
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    ZoyaAnimatedCore(
                        isListening = isListening,
                        isSpeaking = isSpeaking,
                        isThinking = isThinking,
                        audioLevel = audioLevel,
                        size = 176.dp
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = language.nativeGreeting,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                                    PackageManager.PERMISSION_GRANTED
                                ) {
                                    viewModel.startVoiceListening { onNavigateTab(ZoyaTab.VOICE) }
                                } else {
                                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dashboard_speak_button")
                        ) {
                            Icon(Icons.Default.Mic, contentDescription = "Speak to Zoya")
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Speak")
                        }
                        FilledTonalButton(
                            onClick = { onNavigateTab(ZoyaTab.VOICE) },
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("dashboard_open_chat_button")
                        ) {
                            Text("AI Console")
                        }
                    }
                }
            }

            // Quick Launch Grid (Vision, Gestures, Floating Bubble, Offline)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ZoyaHudCard(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_vision_card"),
                    onClick = { onNavigateTab(ZoyaTab.VISION) }
                ) {
                    Icon(Icons.Default.CameraAlt, contentDescription = "Vision AI", tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Vision AI", style = MaterialTheme.typography.titleMedium)
                    Text("OCR & Objects", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                ZoyaHudCard(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_gestures_card"),
                    onClick = { onNavigateTab(ZoyaTab.GESTURES) }
                ) {
                    Icon(Icons.Default.PanTool, contentDescription = "Hand Gestures", tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text("Gestures", style = MaterialTheme.typography.titleMedium)
                    Text("Hand Control", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ZoyaHudCard(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_bubble_card"),
                    onClick = {
                        if (isBubbleRunning) {
                            viewModel.automationEngine.stopFloatingBubble()
                        } else if (!Settings.canDrawOverlays(context)) {
                            context.startActivity(viewModel.automationEngine.openOverlaySettingsIntent())
                        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                            PackageManager.PERMISSION_GRANTED
                        ) {
                            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            viewModel.automationEngine.startFloatingBubble()
                        }
                    }
                ) {
                    Icon(Icons.Default.BubbleChart, contentDescription = "Floating Bubble", tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (isBubbleRunning) "Bubble Active" else "Floating Orb",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (Settings.canDrawOverlays(context)) "Tap to toggle" else "Grant overlay",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                ZoyaHudCard(
                    modifier = Modifier
                        .weight(1f)
                        .testTag("dashboard_offline_card"),
                    onClick = { viewModel.setForceOfflineMode(!forceOffline) }
                ) {
                    Icon(Icons.Default.CloudOff, contentDescription = "Offline Mode", tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = if (forceOffline) "Offline: ON" else "Offline Mode",
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text("Basic local AI", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            // Telemetry + Weather Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ZoyaHudCard(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.BatteryChargingFull, contentDescription = "Battery", tint = MaterialTheme.colorScheme.tertiary)
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("${extras.telemetry.batteryPercent}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Wifi, contentDescription = "Network", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(extras.telemetry.connectionType, style = MaterialTheme.typography.labelSmall)
                    }
                }

                ZoyaHudCard(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.WbSunny, contentDescription = "Weather", tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(6.dp))
                            if (extras.weatherLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text(
                                    text = extras.weather?.let { "${it.temperatureC}°C" } ?: "--°C",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        IconButton(
                            onClick = {
                                if (ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
                                    PackageManager.PERMISSION_GRANTED
                                ) {
                                    viewModel.refreshWeather(true)
                                } else {
                                    locationLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                                }
                            },
                            modifier = Modifier.size(48.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Weather")
                        }
                    }
                    Text(
                        text = extras.weather?.let { "${it.conditionLabel} • ${it.locationName}" }
                            ?: (extras.weatherError ?: "Tap refresh for weather"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Live Web Search Widget
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Text("Live Web Search", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = { Text("Search Wikipedia / DuckDuckGo...") },
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("dashboard_web_search_input")
                    )
                    Button(
                        onClick = { viewModel.runWebSearch(searchQuery) },
                        enabled = !extras.webSearching && searchQuery.isNotBlank(),
                        modifier = Modifier
                            .height(52.dp)
                            .testTag("dashboard_web_search_button")
                    ) {
                        Icon(Icons.Default.Search, contentDescription = "Search Web")
                    }
                }
                extras.webSearchResult?.let { res ->
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(res.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
                    Text(res.summary, style = MaterialTheme.typography.bodyMedium)
                    TextButton(
                        onClick = {
                            viewModel.runQuickAutomation(
                                title = "Open Web Result",
                                type = AutomationActionType.WEB,
                                payload = res.sourceUrl
                            )
                        }
                    ) {
                        Text("Open Full Result in Browser")
                    }
                }
            }

            // Smart Reminders Snapshot
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Smart Reminders", style = MaterialTheme.typography.titleMedium)
                    OutlinedButton(
                        onClick = { onNavigateTab(ZoyaTab.AUTOMATION) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Manage")
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                val reminders = (remindersState as? UiState.Success)?.data.orEmpty().take(3)
                if (reminders.isEmpty()) {
                    Text(
                        text = "No upcoming reminders yet. Ask Zoya or add one in Automation.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    reminders.forEach { rem: SmartReminder ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = rem.completed,
                                onCheckedChange = { viewModel.toggleReminder(rem.id, it) }
                            )
                            Text(
                                text = rem.title,
                                style = MaterialTheme.typography.bodyLarge,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        }
    }
}
