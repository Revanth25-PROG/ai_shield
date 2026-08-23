package com.aiprivacyshield.app.camera

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import org.tensorflow.lite.Interpreter
import org.tensorflow.lite.support.common.FileUtil
import java.io.FileInputStream
import java.nio.MappedByteBuffer
import java.nio.channels.FileChannel
import kotlin.math.max
import kotlin.math.min

/**
 * On-device "is another camera/phone pointed at the screen?" detector.
 *
 * HOW IT WORKS
 * ------------
 * We run a small pretrained object-detection model (YOLOv8n / YOLOv5n exported
 * to TFLite, trained on COCO) directly on the phone. COCO's 80 classes include
 * "cell phone", so a generic pretrained model already recognizes phones/cameras
 * without any custom training. Every frame is processed and discarded in
 * memory -- nothing is written to disk or sent over the network.
 *
 * You must supply the .tflite model yourself (see README "Getting the model").
 * If no model file is present at assets/model.tflite, this class transparently
 * falls back to DEMO_MODE, which lets you demonstrate the full detect -> hide ->
 * restore pipeline using a simulated detection instead of a real model. This
 * keeps the rest of the app (UI, FLAG_SECURE, threat response) fully working
 * even before you've wired up a real weights file.
 *
 * LIMITATION (be upfront about this in any demo/pitch):
 * This detects "a phone/camera-like object is pointed at this screen" with the
 * accuracy of a generic pretrained detector. It is a deterrent / early-warning
 * signal, not a guarantee -- a fast or well-hidden camera can still capture a
 * frame before the overlay engages. See README "Limitations".
 */
class CameraThreatDetector(
    private val context: Context,
    private val onThreatStateChanged: (ThreatState) -> Unit,
    private val confidenceThreshold: Float = 0.55f,
    // How many consecutive "threat" frames are required before we actually
    // trigger the UI, to avoid flicker on a single noisy frame.
    private val consecutiveFramesRequired: Int = 2
) : ImageAnalysis.Analyzer {

    companion object {
        private const val TAG = "ThreatDetector"
        private const val MODEL_ASSET = "model.tflite"
        private const val LABELS_ASSET = "labels.txt"
        private const val TARGET_LABEL = "cell phone"
        private const val INPUT_SIZE = 320 // matches typical YOLOv8n-320 export
    }

    private var interpreter: Interpreter? = null
    private var labels: List<String> = emptyList()
    var demoMode: Boolean = false
        private set

    private var consecutiveThreatFrames = 0
    private var consecutiveClearFrames = 0

    init {
        try {
            val model = loadModelFile()
            interpreter = Interpreter(model)
            labels = FileUtil.loadLabels(context, LABELS_ASSET)
            Log.i(TAG, "Loaded on-device model with ${labels.size} labels")
        } catch (e: Exception) {
            // No model bundled yet -> fall back to demo mode so the rest of the
            // app is still fully demoable. See README for how to add a real model.
            Log.w(TAG, "No TFLite model found in assets, running in DEMO_MODE: ${e.message}")
            demoMode = true
        }
    }

    /** Manually flip demo mode on, e.g. from the Settings screen, even if a real model is loaded. */
    fun setDemoMode(enabled: Boolean) {
        demoMode = enabled
    }

    /** Used by the Demo screen to simulate an incoming camera threat without real hardware. */
    fun simulateThreat(detected: Boolean) {
        onThreatStateChanged(
            ThreatState(
                isThreatDetected = detected,
                detections = if (detected) listOf(
                    Detection("cell phone", 0.91f, 0.3f, 0.3f, 0.7f, 0.7f)
                ) else emptyList(),
                lastUpdatedMs = System.currentTimeMillis()
            )
        )
    }

    override fun analyze(image: ImageProxy) {
        try {
            if (demoMode || interpreter == null) {
                // Demo mode does not run inference on real frames; the Demo
                // screen drives state via simulateThreat() instead.
                return
            }

            val bitmap = image.toBitmap() ?: return
            val detections = runInference(bitmap)
            val phoneDetections = detections.filter {
                it.label == TARGET_LABEL && it.confidence >= confidenceThreshold
            }

            if (phoneDetections.isNotEmpty()) {
                consecutiveThreatFrames++
                consecutiveClearFrames = 0
            } else {
                consecutiveClearFrames++
                consecutiveThreatFrames = 0
            }

            if (consecutiveThreatFrames >= consecutiveFramesRequired) {
                onThreatStateChanged(
                    ThreatState(true, phoneDetections, System.currentTimeMillis())
                )
            } else if (consecutiveClearFrames >= consecutiveFramesRequired) {
                onThreatStateChanged(
                    ThreatState(false, emptyList(), System.currentTimeMillis())
                )
            }
        } catch (e: Exception) {
            Log.e(TAG, "Frame analysis failed", e)
        } finally {
            image.close() // critical: always release the frame back to CameraX
        }
    }

    private fun loadModelFile(): MappedByteBuffer {
        val fd = context.assets.openFd(MODEL_ASSET)
        FileInputStream(fd.fileDescriptor).use { input ->
            return input.channel.map(
                FileChannel.MapMode.READ_ONLY,
                fd.startOffset,
                fd.declaredLength
            )
        }
    }

    /**
     * Runs the interpreter on a single bitmap and parses raw YOLO output into
     * Detection objects. This parser assumes a standard Ultralytics YOLOv8
     * TFLite export shape of [1, 4+numClasses, numAnchors] (already NMS-free
     * output); adjust here if you export a different model layout.
     */
    private fun runInference(bitmap: Bitmap): List<Detection> {
        val interp = interpreter ?: return emptyList()
        val resized = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true)
        val inputBuffer = bitmapToFloatBuffer(resized)

        val outputShape = interp.getOutputTensor(0).shape() // e.g. [1, 84, 2100]
        val numAttrs = outputShape[1]
        val numAnchors = outputShape[2]
        val output = Array(1) { Array(numAttrs) { FloatArray(numAnchors) } }

        interp.run(inputBuffer, output)

        val numClasses = numAttrs - 4
        val raw = mutableListOf<Detection>()

        for (a in 0 until numAnchors) {
            var bestClass = -1
            var bestScore = 0f
            for (c in 0 until numClasses) {
                val score = output[0][4 + c][a]
                if (score > bestScore) {
                    bestScore = score
                    bestClass = c
                }
            }
            if (bestClass < 0 || bestScore < confidenceThreshold) continue

            val cx = output[0][0][a]
            val cy = output[0][1][a]
            val w = output[0][2][a]
            val h = output[0][3][a]

            raw.add(
                Detection(
                    label = labels.getOrElse(bestClass) { "class_$bestClass" },
                    confidence = bestScore,
                    boxLeft = max(0f, cx - w / 2f),
                    boxTop = max(0f, cy - h / 2f),
                    boxRight = min(1f, cx + w / 2f),
                    boxBottom = min(1f, cy + h / 2f)
                )
            )
        }
        return nonMaxSuppress(raw)
    }

    private fun nonMaxSuppress(detections: List<Detection>, iouThreshold: Float = 0.45f): List<Detection> {
        val sorted = detections.sortedByDescending { it.confidence }.toMutableList()
        val kept = mutableListOf<Detection>()
        while (sorted.isNotEmpty()) {
            val best = sorted.removeAt(0)
            kept.add(best)
            sorted.removeAll { iou(best, it) > iouThreshold }
        }
        return kept
    }

    private fun iou(a: Detection, b: Detection): Float {
        val left = max(a.boxLeft, b.boxLeft)
        val top = max(a.boxTop, b.boxTop)
        val right = min(a.boxRight, b.boxRight)
        val bottom = min(a.boxBottom, b.boxBottom)
        val intersection = max(0f, right - left) * max(0f, bottom - top)
        val areaA = (a.boxRight - a.boxLeft) * (a.boxBottom - a.boxTop)
        val areaB = (b.boxRight - b.boxLeft) * (b.boxBottom - b.boxTop)
        val union = areaA + areaB - intersection
        return if (union <= 0f) 0f else intersection / union
    }

    private fun bitmapToFloatBuffer(bitmap: Bitmap): java.nio.ByteBuffer {
        val buffer = java.nio.ByteBuffer.allocateDirect(4 * INPUT_SIZE * INPUT_SIZE * 3)
        buffer.order(java.nio.ByteOrder.nativeOrder())
        val pixels = IntArray(INPUT_SIZE * INPUT_SIZE)
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE)
        for (pixel in pixels) {
            buffer.putFloat(((pixel shr 16) and 0xFF) / 255f) // R
            buffer.putFloat(((pixel shr 8) and 0xFF) / 255f)  // G
            buffer.putFloat((pixel and 0xFF) / 255f)          // B
        }
        buffer.rewind()
        return buffer
    }

    fun close() {
        interpreter?.close()
        interpreter = null
    }
}

/** Minimal, dependency-free YUV_420_888 -> Bitmap conversion for CameraX ImageProxy frames. */
private fun ImageProxy.toBitmap(): Bitmap? {
    return try {
        val yBuffer = planes[0].buffer
        val uBuffer = planes[1].buffer
        val vBuffer = planes[2].buffer
        val ySize = yBuffer.remaining()
        val uSize = uBuffer.remaining()
        val vSize = vBuffer.remaining()
        val nv21 = ByteArray(ySize + uSize + vSize)
        yBuffer.get(nv21, 0, ySize)
        vBuffer.get(nv21, ySize, vSize)
        uBuffer.get(nv21, ySize + vSize, uSize)

        val yuvImage = android.graphics.YuvImage(
            nv21, android.graphics.ImageFormat.NV21, width, height, null
        )
        val out = java.io.ByteArrayOutputStream()
        yuvImage.compressToJpeg(android.graphics.Rect(0, 0, width, height), 90, out)
        val jpegBytes = out.toByteArray()
        android.graphics.BitmapFactory.decodeByteArray(jpegBytes, 0, jpegBytes.size)
    } catch (e: Exception) {
        null
    }
}
