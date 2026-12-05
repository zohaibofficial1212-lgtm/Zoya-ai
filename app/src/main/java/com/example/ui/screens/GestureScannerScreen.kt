package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.PanTool
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.GestureAction
import com.example.data.model.GestureType
import com.example.data.model.UiState
import com.example.ui.components.ZoyaHudCard
import com.example.ui.components.ZoyaStatusBadge
import com.example.ui.state.ZoyaTab
import com.example.ui.viewmodel.ZoyaViewModel
import com.example.vision.HandGestureFrameAnalyzer
import java.util.concurrent.Executors

@Composable
fun GestureScannerScreen(
    viewModel: ZoyaViewModel,
    onNavigateTab: (ZoyaTab) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val gestureState by viewModel.gestureState.collectAsStateWithLifecycle()
    val mappingsState by viewModel.gestureMappingsState.collectAsStateWithLifecycle()

    var hasCameraPerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var scannerActive by remember { mutableStateOf(false) }
    var imageCapture by remember { mutableStateOf<ImageCapture?>(null) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPerm = granted
        if (granted) scannerActive = true
    }

    val mappings = (mappingsState as? UiState.Success)?.data.orEmpty()
    val avgSensitivity = remember(mappings) {
        mappings.firstOrNull()?.sensitivity?.toFloat() ?: 0.72f
    }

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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("HAND GESTURE HUD", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
                ZoyaStatusBadge(
                    label = when {
                        !hasCameraPerm -> "CAMERA DENIED"
                        scannerActive && gestureState.gestureModeActive -> "GESTURE ARMED"
                        scannerActive -> "TRACKING LIVE"
                        else -> "SCANNER IDLE"
                    },
                    active = hasCameraPerm && scannerActive
                )
            }

            // Camera Preview + Real-Time Hand Tracking Box
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center
            ) {
                if (hasCameraPerm && scannerActive) {
                    val previewView = remember { PreviewView(context) }
                    val analysisExecutor = remember { Executors.newSingleThreadExecutor() }

                    DisposableEffect(lifecycleOwner, scannerActive) {
                        val future = ProcessCameraProvider.getInstance(context)
                        val mainExec = ContextCompat.getMainExecutor(context)
                        future.addListener({
                            try {
                                val provider = future.get()
                                val preview = Preview.Builder().build().also {
                                    it.surfaceProvider = previewView.surfaceProvider
                                }
                                val capture = ImageCapture.Builder().build()
                                imageCapture = capture

                                val analysis = ImageAnalysis.Builder()
                                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                                    .build()
                                    .also {
                                        it.setAnalyzer(
                                            analysisExecutor,
                                            HandGestureFrameAnalyzer(
                                                isFrontCamera = true,
                                                sensitivityProvider = { avgSensitivity },
                                                onTelemetry = { telemetry ->
                                                    viewModel.updateLiveHandTelemetry(telemetry, onNavigateTab)
                                                }
                                            )
                                        )
                                    }

                                provider.unbindAll()
                                provider.bindToLifecycle(
                                    lifecycleOwner,
                                    CameraSelector.DEFAULT_FRONT_CAMERA,
                                    preview,
                                    capture,
                                    analysis
                                )
                            } catch (_: Exception) {
                            }
                        }, mainExec)

                        onDispose {
                            try {
                                future.get().unbindAll()
                            } catch (_: Exception) {
                            }
                            analysisExecutor.shutdown()
                        }
                    }

                    AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

                    // Visual Hand Tracking Overlay
                    val primaryColor = MaterialTheme.colorScheme.primary
                    val tertiaryColor = MaterialTheme.colorScheme.tertiary
                    val telemetry = gestureState.liveTelemetry
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        telemetry.boundingBoxNormalized?.let { box ->
                            val left = box.left * size.width
                            val top = box.top * size.height
                            val w = (box.right - box.left) * size.width
                            val h = (box.bottom - box.top) * size.height
                            drawRect(
                                color = if (telemetry.liveGesture != null) tertiaryColor else primaryColor,
                                topLeft = Offset(left, top),
                                size = Size(w, h),
                                style = Stroke(width = 3.dp.toPx())
                            )
                        }
                    }
                } else {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(18.dp)
                    ) {
                        Icon(
                            imageVector = if (hasCameraPerm) Icons.Default.PanTool else Icons.Default.VideocamOff,
                            contentDescription = "Gesture Camera Status",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(44.dp)
                        )
                        Text(
                            text = if (!hasCameraPerm) {
                                "Camera permission is denied or unavailable. Hand gesture recognition cannot operate without active camera access."
                            } else {
                                "Activate front camera to start real-time hand tracking & gesture calibration."
                            },
                            style = MaterialTheme.typography.bodyMedium
                        )
                        Button(
                            onClick = {
                                if (hasCameraPerm) scannerActive = true
                                else permLauncher.launch(Manifest.permission.CAMERA)
                            },
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("gesture_activate_camera_button")
                        ) {
                            Text(if (hasCameraPerm) "Start Gesture Scanner" else "Grant Camera Permission")
                        }
                    }
                }
            }

            // Live Gesture Telemetry Readout
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                val t = gestureState.liveTelemetry
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = when {
                                !hasCameraPerm || !scannerActive -> "Tracking Inactive"
                                t.liveGesture != null -> "Detected: ${t.liveGesture.label}"
                                t.handDetected -> "Hand Tracked (${(t.confidence * 100).toInt()}%)"
                                else -> "Show your hand in frame"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        if (gestureState.lastTriggeredBanner.isNotBlank()) {
                            Text(
                                text = gestureState.lastTriggeredBanner,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }
                    Switch(
                        checked = gestureState.gestureModeActive,
                        onCheckedChange = { viewModel.toggleGestureMode(it) },
                        enabled = hasCameraPerm && scannerActive
                    )
                }

                if (hasCameraPerm && scannerActive) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(
                            onClick = {
                                val cap = imageCapture ?: return@FilledTonalButton
                                cap.takePicture(
                                    ContextCompat.getMainExecutor(context),
                                    object : ImageCapture.OnImageCapturedCallback() {
                                        override fun onCaptureSuccess(image: ImageProxy) {
                                            val bmp = gestureProxyToBitmap(image)
                                            image.close()
                                            if (bmp != null) viewModel.verifyGestureWithGemini(bmp)
                                        }

                                        override fun onError(exception: ImageCaptureException) {}
                                    }
                                )
                            },
                            enabled = !gestureState.isVerifyingWithAi,
                            modifier = Modifier.weight(1f)
                        ) {
                            if (gestureState.isVerifyingWithAi) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            } else {
                                Text("Verify Frame w/ Gemini")
                            }
                        }
                        OutlinedButton(
                            onClick = { scannerActive = false },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Stop Camera")
                        }
                    }
                    if (gestureState.aiVerificationText.isNotBlank()) {
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(gestureState.aiVerificationText, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            // Calibration & Gesture-to-Action Customization
            ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Tune, contentDescription = "Gesture Calibration", tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Calibration & Custom Shortcuts", style = MaterialTheme.typography.titleMedium)
                }
                gestureState.calibrationTarget?.let { target ->
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Calibrating ${target.label}: ${target.instruction}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text("Note: Hand gestures are convenience shortcuts and are never used as biometric security.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            mappings.forEach { mapping ->
                val gesture = GestureType.fromRaw(mapping.gestureKey)
                val currentAction = GestureAction.fromRaw(mapping.actionKey)
                var dropdownExpanded by remember { mutableStateOf(false) }

                ZoyaHudCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(gesture.label, style = MaterialTheme.typography.titleMedium)
                                if (mapping.calibrated) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        Icons.Default.CheckCircle,
                                        contentDescription = "Calibrated",
                                        tint = MaterialTheme.colorScheme.tertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            }
                            Text(gesture.instruction, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = mapping.enabled,
                            onCheckedChange = {
                                viewModel.updateGestureMappingConfig(mapping.id, enabled = it)
                            }
                        )
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            OutlinedButton(
                                onClick = { dropdownExpanded = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp)
                            ) {
                                Text(currentAction.label, maxLines = 1)
                            }
                            DropdownMenu(
                                expanded = dropdownExpanded,
                                onDismissRequest = { dropdownExpanded = false }
                            ) {
                                GestureAction.entries.forEach { act ->
                                    DropdownMenuItem(
                                        text = { Text(act.label) },
                                        onClick = {
                                            dropdownExpanded = false
                                            viewModel.updateGestureMappingConfig(mapping.id, action = act)
                                        }
                                    )
                                }
                            }
                        }

                        FilledTonalButton(
                            onClick = {
                                if (!hasCameraPerm) permLauncher.launch(Manifest.permission.CAMERA)
                                else {
                                    scannerActive = true
                                    viewModel.startGestureCalibration(gesture)
                                }
                            },
                            modifier = Modifier.height(48.dp)
                        ) {
                            Text(if (gestureState.calibrationTarget == gesture) "Waiting..." else "Calibrate")
                        }
                    }

                    Text("Sensitivity: ${(mapping.sensitivity * 100).toInt()}%", style = MaterialTheme.typography.labelSmall)
                    Slider(
                        value = mapping.sensitivity.toFloat(),
                        onValueChange = { newVal ->
                            viewModel.updateGestureMappingConfig(mapping.id, sensitivity = newVal.toDouble())
                        },
                        valueRange = 0.2f..1.0f
                    )
                }
            }
        }
    }
}

private fun gestureProxyToBitmap(image: ImageProxy): Bitmap? {
    val buffer = image.planes.firstOrNull()?.buffer ?: return null
    val bytes = ByteArray(buffer.remaining())
    buffer.get(bytes)
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
}
