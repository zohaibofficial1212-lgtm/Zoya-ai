package com.example.vision

import android.graphics.Bitmap
import android.graphics.RectF
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.example.data.model.GestureType
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.abs

data class VisionOcrAndLabelResult(
    val detectedLabels: List<String>,
    val extractedText: String
)

data class LiveHandTelemetry(
    val handDetected: Boolean,
    val boundingBoxNormalized: RectF?,
    val liveGesture: GestureType?,
    val confidence: Float,
    val spreadScore: Float,
    val motionDeltaX: Float
)

class OnDeviceVisionScanner {
    private val textRecognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
    private val imageLabeler = ImageLabeling.getClient(ImageLabelerOptions.DEFAULT_OPTIONS)

    suspend fun scanBitmap(bitmap: Bitmap): VisionOcrAndLabelResult {
        val image = InputImage.fromBitmap(bitmap, 0)
        val labels = runLabeler(image)
        val text = runOcr(image)
        return VisionOcrAndLabelResult(
            detectedLabels = labels,
            extractedText = text
        )
    }

    private suspend fun runLabeler(image: InputImage): List<String> =
        suspendCancellableCoroutine { cont ->
            imageLabeler.process(image)
                .addOnSuccessListener { items ->
                    if (cont.isActive) {
                        cont.resume(items.take(6).map { "${it.text} (${(it.confidence * 100).toInt()}%)" })
                    }
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume(emptyList())
                }
        }

    private suspend fun runOcr(image: InputImage): String =
        suspendCancellableCoroutine { cont ->
            textRecognizer.process(image)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result.text.trim())
                }
                .addOnFailureListener {
                    if (cont.isActive) cont.resume("")
                }
        }

    fun close() {
        textRecognizer.close()
        imageLabeler.close()
    }
}

/**
 * Real-time CameraX ImageAnalysis hand region & motion gesture analyzer.
 * Computes YCbCr skin-tone cluster bounds, aspect/spread geometry, and centroid velocity.
 */
class HandGestureFrameAnalyzer(
    private val isFrontCamera: Boolean = true,
    private val sensitivityProvider: () -> Float = { 0.72f },
    private val onTelemetry: (LiveHandTelemetry) -> Unit
) : ImageAnalysis.Analyzer {

    private var prevCenterX: Float? = null
    private var lastAnalyzedMs = 0L
    private var cooldownUntilMs = 0L

    override fun analyze(imageProxy: ImageProxy) {
        val now = System.currentTimeMillis()
        if (now - lastAnalyzedMs < 90L) {
            imageProxy.close()
            return
        }
        lastAnalyzedMs = now

        try {
            val planes = imageProxy.planes
            if (planes.size < 3) {
                imageProxy.close()
                return
            }

            val yBuffer = planes[0].buffer
            val uBuffer = planes[1].buffer
            val vBuffer = planes[2].buffer

            val yRowStride = planes[0].rowStride
            val uvRowStride = planes[1].rowStride
            val uvPixelStride = planes[1].pixelStride

            val width = imageProxy.width
            val height = imageProxy.height
            val step = 6

            var minX = width
            var maxX = 0
            var minY = height
            var maxY = 0
            var skinCount = 0
            var totalSampled = 0
            var upperCount = 0
            var lowerCount = 0

            val yLimit = height / 2
            var y = 0
            while (y < height) {
                val uvRow = (y / 2) * uvRowStride
                val yRow = y * yRowStride
                var x = 0
                while (x < width) {
                    totalSampled++
                    val yVal = yBuffer.get(yRow + x).toInt() and 0xFF
                    val uvIndex = uvRow + (x / 2) * uvPixelStride
                    val cb = uBuffer.get(uvIndex).toInt() and 0xFF
                    val cr = vBuffer.get(uvIndex).toInt() and 0xFF

                    // Standard YCbCr skin-cluster envelope
                    if (yVal > 50 && cb in 77..127 && cr in 133..175) {
                        skinCount++
                        if (x < minX) minX = x
                        if (x > maxX) maxX = x
                        if (y < minY) minY = y
                        if (y > maxY) maxY = y
                        if (y < yLimit) upperCount++ else lowerCount++
                    }
                    x += step
                }
                y += step
            }

            val fillRatio = if (totalSampled > 0) skinCount.toFloat() / totalSampled else 0f
            val sensitivity = sensitivityProvider().coerceIn(0.2f, 1.0f)
            val minFill = 0.03f * (1.25f - sensitivity)

            if (fillRatio < minFill || maxX <= minX || maxY <= minY) {
                prevCenterX = null
                onTelemetry(
                    LiveHandTelemetry(
                        handDetected = false,
                        boundingBoxNormalized = null,
                        liveGesture = null,
                        confidence = 0f,
                        spreadScore = 0f,
                        motionDeltaX = 0f
                    )
                )
                return
            }

            val normLeft = (minX.toFloat() / width).coerceIn(0f, 1f)
            val normRight = (maxX.toFloat() / width).coerceIn(0f, 1f)
            val normTop = (minY.toFloat() / height).coerceIn(0f, 1f)
            val normBottom = (maxY.toFloat() / height).coerceIn(0f, 1f)
            val mappedLeft = if (isFrontCamera) 1f - normRight else normLeft
            val mappedRight = if (isFrontCamera) 1f - normLeft else normRight

            val box = RectF(mappedLeft, normTop, mappedRight, normBottom)
            val centerX = (mappedLeft + mappedRight) / 2f
            val deltaX = prevCenterX?.let { centerX - it } ?: 0f
            prevCenterX = centerX

            val boxW = (mappedRight - mappedLeft).coerceAtLeast(0.01f)
            val boxH = (normBottom - normTop).coerceAtLeast(0.01f)
            val boxArea = boxW * boxH
            val spreadScore = (fillRatio / boxArea.coerceAtLeast(0.05f)).coerceIn(0f, 1.5f)
            val aspect = boxH / boxW

            val swipeThreshold = 0.14f * (1.25f - sensitivity)
            val detectedGesture: GestureType? = when {
                now < cooldownUntilMs -> null
                deltaX > swipeThreshold -> {
                    cooldownUntilMs = now + 900L
                    GestureType.SWIPE_RIGHT
                }
                deltaX < -swipeThreshold -> {
                    cooldownUntilMs = now + 900L
                    GestureType.SWIPE_LEFT
                }
                aspect > 1.35f && upperCount > lowerCount * 1.25f -> GestureType.PEACE_SIGN
                aspect > 1.15f && spreadScore > 0.42f -> GestureType.THUMBS_UP
                boxArea > 0.14f && spreadScore < 0.55f -> GestureType.OPEN_PALM
                boxArea in 0.04f..0.12f && abs(aspect - 1f) < 0.35f -> GestureType.PINCH
                else -> null
            }

            val confidence = (fillRatio * 4.5f).coerceIn(0.35f, 0.96f)
            onTelemetry(
                LiveHandTelemetry(
                    handDetected = true,
                    boundingBoxNormalized = box,
                    liveGesture = detectedGesture,
                    confidence = confidence,
                    spreadScore = spreadScore,
                    motionDeltaX = deltaX
                )
            )
        } finally {
            imageProxy.close()
        }
    }
}
