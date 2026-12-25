package com.example.domain.model

enum class MediaKind(val label: String) {
    VIDEO("Video"),
    IMAGE("Photo"),
    AUDIO("Audio"),
}

enum class ImportValidationStatus {
    VALID,
    WARNING,
    UNAVAILABLE,
}

data class MediaAsset(
    val id: Long,
    val projectId: Long,
    val uri: String,
    val displayName: String,
    val mediaKind: MediaKind,
    val mimeType: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val frameRate: Float?,
    val hasAudio: Boolean,
    val fileSizeBytes: Long,
    val thumbnailPath: String?,
    val hasPersistedPermission: Boolean,
    val validationStatus: ImportValidationStatus,
    val validationNote: String?,
    val importedAtMs: Long,
)

data class MediaProbeResult(
    val uri: String,
    val displayName: String,
    val mediaKind: MediaKind,
    val mimeType: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val frameRate: Float?,
    val hasAudio: Boolean,
    val fileSizeBytes: Long,
    val thumbnailPath: String?,
    val hasPersistedPermission: Boolean,
    val validationStatus: ImportValidationStatus,
    val validationNote: String?,
)

sealed interface MediaProbeOutcome {
    data class Success(val metadata: MediaProbeResult) : MediaProbeOutcome
    data class Rejected(val displayName: String, val reason: String) : MediaProbeOutcome
}

data class RejectedMediaItem(
    val displayName: String,
    val reason: String,
)

data class ImportBatchResult(
    val importedCount: Int,
    val warningCount: Int,
    val rejectedItems: List<RejectedMediaItem>,
)
