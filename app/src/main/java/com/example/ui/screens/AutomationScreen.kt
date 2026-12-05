package com.example.ui.screens

import android.net.Uri
import android.provider.OpenableColumns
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.AutomationActionType
import com.example.data.model.NoteCategory
import com.example.data.model.UiState
import com.example.ui.components.ZoyaHudCard
import com.example.ui.viewmodel.ZoyaViewModel

@Composable
fun AutomationScreen(viewModel: ZoyaViewModel) {
    val context = LocalContext.current
    val extras by viewModel.dashboardExtras.collectAsStateWithLifecycle()
    val notesState by viewModel.notesState.collectAsStateWithLifecycle()
    val remindersState by viewModel.remindersState.collectAsStateWithLifecycle()
    val automationsState by viewModel.automationsState.collectAsStateWithLifecycle()
    val cachedNotes by viewModel.cachedOfflineNotes.collectAsStateWithLifecycle()

    var selectedSubTab by remember { mutableIntStateOf(0) }
    val subTabs = listOf("Controls", "Notes & Docs", "Reminders", "History")

    var appSearch by remember { mutableStateOf("") }
    var navDest by remember { mutableStateOf("") }
    var alarmTime by remember { mutableStateOf("07:00") }
    var selectedFileInfo by remember { mutableStateOf("") }

    val filePickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            var name = uri.lastPathSegment ?: "Selected File"
            var sizeBytes = 0L
            cursor?.use {
                val nameIdx = it.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = it.getColumnIndex(OpenableColumns.SIZE)
                if (it.moveToFirst()) {
                    if (nameIdx >= 0) name = it.getString(nameIdx)
                    if (sizeIdx >= 0) sizeBytes = it.getLong(sizeIdx)
                }
            }
            val previewText = try {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { r ->
                    r.readText().take(400)
                }.orEmpty()
            } catch (_: Exception) {
                ""
            }
            selectedFileInfo = "File: $name (${sizeBytes / 1024} KB)" +
                if (previewText.isNotBlank()) "\nPreview: $previewText" else ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(modifier = Modifier.widthIn(max = 720.dp).fillMaxSize()) {
            Text(
                text = "PHONE AUTOMATION",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary
            )
            Spacer(modifier = Modifier.height(8.dp))

            TabRow(selectedTabIndex = selectedSubTab) {
                subTabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedSubTab == idx,
                        onClick = { selectedSubTab = idx },
                        text = { Text(label, maxLines = 1) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when (selectedSubTab) {
                0 -> ControlsSubTab(
                    viewModel = viewModel,
                    appSearch = appSearch,
                    onAppSearchChange = { appSearch = it },
                    navDest = navDest,
                    onNavDestChange = { navDest = it },
                    alarmTime = alarmTime,
                    onAlarmTimeChange = { alarmTime = it },
                    installedAppsCount = extras.installedApps.size,
                    installedApps = extras.installedApps.filter {
                        appSearch.isBlank() || it.label.contains(appSearch, ignoreCase = true)
                    }.take(12),
                    selectedFileInfo = selectedFileInfo,
                    onPickFile = { filePickerLauncher.launch(arrayOf("*/*")) }
                )
                1 -> NotesAndDocsSubTab(viewModel, notesState, cachedNotes, extras.generatedDocument, extras.isGeneratingDocument)
                2 -> RemindersSubTab(viewModel, remindersState)
                3 -> HistoryAndRoutinesSubTab(viewModel, automationsState)
            }
        }
    }
}

@Composable
private fun ControlsSubTab(
    viewModel: ZoyaViewModel,
    appSearch: String,
    onAppSearchChange: (String) -> Unit,
    navDest: String,
    onNavDestChange: (String) -> Unit,
    alarmTime: String,
    onAlarmTimeChange: (String) -> Unit,
    installedAppsCount: Int,
    installedApps: List<com.example.automation.InstalledAppInfo>,
    selectedFileInfo: String,
    onPickFile: () -> Unit
) {
    val context = LocalContext.current
    val (notifGranted, notifs) = viewModel.automationEngine.readNotificationsIfPermitted()
    val accessGranted = viewModel.automationEngine.isAccessibilityGranted()

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Media Playback Controls
        item {
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Text("Media Playback Control", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    IconButton(
                        onClick = { viewModel.runQuickAutomation("Previous Track", AutomationActionType.MEDIA, "PREVIOUS") },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.SkipPrevious, contentDescription = "Previous Track")
                    }
                    IconButton(
                        onClick = { viewModel.runQuickAutomation("Play Media", AutomationActionType.MEDIA, "PLAY_PAUSE") },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = "Play / Pause")
                    }
                    IconButton(
                        onClick = { viewModel.runQuickAutomation("Pause Media", AutomationActionType.MEDIA, "PAUSE") },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.Pause, contentDescription = "Pause")
                    }
                    IconButton(
                        onClick = { viewModel.runQuickAutomation("Next Track", AutomationActionType.MEDIA, "NEXT") },
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(Icons.Default.SkipNext, contentDescription = "Next Track")
                    }
                }
            }
        }

        // Installed App Launcher
        item {
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Apps, contentDescription = "Installed Apps", tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Launch Installed Apps ($installedAppsCount detected)", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = appSearch,
                    onValueChange = onAppSearchChange,
                    label = { Text("Filter installed apps...") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(installedApps, key = { it.packageName }) { app ->
                        OutlinedButton(
                            onClick = {
                                viewModel.runQuickAutomation(
                                    title = "Open ${app.label}",
                                    type = AutomationActionType.OPEN_APP,
                                    payload = app.packageName
                                )
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(app.label, maxLines = 1)
                        }
                    }
                }
            }
        }

        // Settings, Alarm & Navigation
        item {
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Settings, contentDescription = "Settings Shortcuts", tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Phone Settings, Alarm & Maps", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val settingsList = listOf("Wi-Fi", "Bluetooth", "Display", "Sound", "Battery", "TTS Voice")
                    items(settingsList) { itemName ->
                        OutlinedButton(
                            onClick = {
                                viewModel.runQuickAutomation(
                                    title = "Open $itemName Settings",
                                    type = AutomationActionType.SETTINGS,
                                    payload = itemName
                                )
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(itemName)
                        }
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = alarmTime,
                        onValueChange = onAlarmTimeChange,
                        label = { Text("Alarm HH:MM") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = { viewModel.runQuickAutomation("Set Alarm $alarmTime", AutomationActionType.ALARM, alarmTime) },
                        modifier = Modifier.height(50.dp)
                    ) {
                        Icon(Icons.Default.Alarm, contentDescription = "Set Alarm")
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Set Alarm")
                    }
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = navDest,
                        onValueChange = onNavDestChange,
                        label = { Text("Navigate destination") },
                        placeholder = { Text("e.g., Faisal Mosque Islamabad") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = {
                            if (navDest.isNotBlank()) {
                                viewModel.runQuickAutomation("Navigate to $navDest", AutomationActionType.NAVIGATION, navDest)
                            }
                        },
                        modifier = Modifier.height(50.dp)
                    ) {
                        Icon(Icons.Default.Navigation, contentDescription = "Navigate")
                    }
                }
            }
        }

        // Notifications Reader & Accessibility Global Actions
        item {
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Notifications, contentDescription = "Notifications", tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Notification Reader & Accessibility", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(6.dp))
                if (!notifGranted) {
                    Text("Notification Access is off. Grant access in Android Settings to let Zoya read notifications aloud.", style = MaterialTheme.typography.bodyMedium)
                    Spacer(modifier = Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = { context.startActivity(viewModel.automationEngine.openNotificationAccessIntent()) },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Text("Enable Notification Access")
                    }
                } else {
                    Text("${notifs.size} active notifications ready to read.", style = MaterialTheme.typography.bodyMedium)
                    Button(
                        onClick = {
                            val speech = if (notifs.isEmpty()) "Aap ke paas koi naya notification nahi hai."
                            else notifs.take(4).joinToString(". ") { "${it.appName}: ${it.title}, ${it.text}" }
                            viewModel.voiceEngine.speak(speech, viewModel.currentLanguage())
                        },
                        modifier = Modifier.padding(top = 6.dp).height(48.dp)
                    ) {
                        Text("Read Notifications Aloud")
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                if (!accessGranted) {
                    Text("Accessibility Service is off. Enable it to allow Home/Back/Recents/Quick Settings voice triggers.", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(
                        onClick = { context.startActivity(viewModel.automationEngine.openAccessibilitySettingsIntent()) },
                        modifier = Modifier.padding(top = 6.dp).height(48.dp)
                    ) {
                        Text("Open Accessibility Settings")
                    }
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { viewModel.automationEngine.triggerAccessibilityAction("HOME") }) { Text("Home") }
                        OutlinedButton(onClick = { viewModel.automationEngine.triggerAccessibilityAction("BACK") }) { Text("Back") }
                        OutlinedButton(onClick = { viewModel.automationEngine.triggerAccessibilityAction("QUICK_SETTINGS") }) { Text("Quick Settings") }
                    }
                }
            }
        }

        // File Management via Storage Access Framework + Sensitive Action Guard Demo
        item {
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.FolderOpen, contentDescription = "File Manager", tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Supported File Inspection (SAF)", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(6.dp))
                Button(onClick = onPickFile, modifier = Modifier.height(48.dp)) {
                    Text("Inspect File Securely")
                }
                if (selectedFileInfo.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(selectedFileInfo, style = MaterialTheme.typography.bodyMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = {
                        viewModel.runQuickAutomation(
                            title = "Open Security Settings",
                            type = AutomationActionType.SETTINGS,
                            payload = "security",
                            requiresConfirmation = true
                        )
                    },
                    modifier = Modifier.height(48.dp).testTag("sensitive_action_test_button")
                ) {
                    Text("Sensitive Action (Requires Confirm)")
                }
            }
        }
    }
}

@Composable
private fun NotesAndDocsSubTab(
    viewModel: ZoyaViewModel,
    notesState: UiState<List<com.example.data.model.ZoyaNote>>,
    cachedNotes: List<com.example.data.local.CachedNoteEntity>,
    generatedDoc: String,
    isGenerating: Boolean
) {
    var topic by remember { mutableStateOf("") }
    var noteTitle by remember { mutableStateOf("") }
    var noteContent by remember { mutableStateOf("") }
    var docType by remember { mutableStateOf("Document") }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.AutoAwesome, contentDescription = "AI Document Generator", tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Document & Coding Assistant", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Document", "Code Snippet", "Summary").forEach { t ->
                        FilterChip(selected = docType == t, onClick = { docType = t }, label = { Text(t) })
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("Topic or coding task...") },
                    modifier = Modifier.fillMaxWidth().testTag("doc_generator_topic_input")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = { viewModel.generateAiDocument(topic, docType, saveAsNote = true) },
                    enabled = topic.isNotBlank() && !isGenerating,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("doc_generate_button")
                ) {
                    if (isGenerating) CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    else Text("Generate & Save with Zoya AI")
                }
                if (generatedDoc.isNotBlank()) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(generatedDoc, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }

        item {
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Description, contentDescription = "Create Note", tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Quick Note", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = noteTitle,
                    onValueChange = { noteTitle = it },
                    label = { Text("Title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = noteContent,
                    onValueChange = { noteContent = it },
                    label = { Text("Content") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        viewModel.addNote(noteTitle, noteContent, NoteCategory.NOTE)
                        noteTitle = ""
                        noteContent = ""
                    },
                    enabled = noteTitle.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Save Note")
                }
            }
        }

        val liveNotes = (notesState as? UiState.Success)?.data
        if (liveNotes != null) {
            items(liveNotes, key = { it.id }) { note ->
                ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(note.title, style = MaterialTheme.typography.titleMedium)
                            Text(note.category, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                        }
                        IconButton(onClick = { viewModel.deleteNote(note.id) }, modifier = Modifier.size(48.dp)) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Note")
                        }
                    }
                    if (note.content.isNotBlank()) {
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(note.content, style = MaterialTheme.typography.bodyMedium, maxLines = 6)
                    }
                }
            }
        } else {
            items(cachedNotes, key = { it.id }) { note ->
                ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                    Text("${note.title} (Offline Cache)", style = MaterialTheme.typography.titleMedium)
                    Text(note.content, style = MaterialTheme.typography.bodyMedium, maxLines = 4)
                }
            }
        }
    }
}

@Composable
private fun RemindersSubTab(
    viewModel: ZoyaViewModel,
    remindersState: UiState<List<com.example.data.model.SmartReminder>>
) {
    var title by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var alsoAddToCalendar by remember { mutableStateOf(true) }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Text("New Smart Reminder", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Reminder title") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("reminder_title_input")
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = details,
                    onValueChange = { details = it },
                    label = { Text("Details") },
                    modifier = Modifier.fillMaxWidth()
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = alsoAddToCalendar, onCheckedChange = { alsoAddToCalendar = it })
                    Text("Also open Android Calendar event composer", style = MaterialTheme.typography.bodyMedium)
                }
                Button(
                    onClick = {
                        viewModel.addReminder(
                            title = title,
                            details = details,
                            dueAtMillis = System.currentTimeMillis() + 3_600_000L,
                            addToCalendar = alsoAddToCalendar
                        )
                        title = ""
                        details = ""
                    },
                    enabled = title.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("add_reminder_button")
                ) {
                    Text("Save Smart Reminder")
                }
            }
        }

        val itemsList = (remindersState as? UiState.Success)?.data.orEmpty()
        items(itemsList, key = { it.id }) { rem ->
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = rem.completed,
                        onCheckedChange = { viewModel.toggleReminder(rem.id, it) }
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(rem.title, style = MaterialTheme.typography.titleMedium)
                        if (rem.details.isNotBlank()) {
                            Text(rem.details, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    IconButton(onClick = { viewModel.deleteReminder(rem.id) }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete Reminder")
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryAndRoutinesSubTab(
    viewModel: ZoyaViewModel,
    automationsState: UiState<List<com.example.data.model.AutomationRecord>>
) {
    var phrase by remember { mutableStateOf("") }
    var routineTitle by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }

    LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Text("Custom Voice Command & Routine", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = phrase,
                    onValueChange = { phrase = it },
                    label = { Text("Voice trigger phrase (e.g., Zoya study mode)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = routineTitle,
                    onValueChange = { routineTitle = it },
                    label = { Text("Routine name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = { Text("App name or package to launch") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Button(
                    onClick = {
                        viewModel.saveCustomVoiceRoutine(phrase, routineTitle, target)
                        phrase = ""
                        routineTitle = ""
                        target = ""
                    },
                    enabled = phrase.isNotBlank() && routineTitle.isNotBlank(),
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    Text("Save Custom Voice Command")
                }
            }
        }

        val records = (automationsState as? UiState.Success)?.data.orEmpty()
        items(records, key = { it.id }) { rec ->
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(rec.title, style = MaterialTheme.typography.titleMedium)
                    Text(rec.status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                }
                Text("Type: ${rec.actionType} • Trigger: ${rec.commandTrigger}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}
