package com.aiprivacyshield.app.camera

/**
 * Result of a single inference pass over one camera frame.
 * Nothing here ever leaves the device: it is produced from an in-memory
 * bitmap and discarded immediately after the UI consumes it.
 */
data class Detection(
    val label: String,
    val confidence: Float,
    val boxLeft: Float,
    val boxTop: Float,
    val boxRight: Float,
    val boxBottom: Float
)

data class ThreatState(
    val isThreatDetected: Boolean,
    val detections: List<Detection>,
    val lastUpdatedMs: Long
)
