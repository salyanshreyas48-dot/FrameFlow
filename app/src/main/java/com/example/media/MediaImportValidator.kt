package com.example.media

import com.example.domain.model.ImportValidationStatus
import com.example.domain.model.MediaKind

data class RawMediaSnapshot(
    val displayName: String,
    val mediaKind: MediaKind?,
    val mimeType: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val rotationDegrees: Int,
    val frameRate: Float?,
    val hasAudio: Boolean,
    val fileSizeBytes: Long,
    val hasPersistedPermission: Boolean,
    val isReadable: Boolean,
)

sealed interface ValidationDecision {
    data class Accepted(
        val status: ImportValidationStatus,
        val note: String?,
    ) : ValidationDecision

    data class Rejected(val reason: String) : ValidationDecision
}

object MediaImportValidator {

    private const val MAX_SAFE_LONG_EDGE_PX = 3840
    private const val MAX_ABSOLUTE_EDGE_PX = 8192
    private const val MAX_SAFE_FPS = 61f

    fun classifyMimeType(mimeType: String): MediaKind? = when {
        mimeType.startsWith("video/") -> MediaKind.VIDEO
        mimeType.startsWith("image/") -> MediaKind.IMAGE
        mimeType.startsWith("audio/") -> MediaKind.AUDIO
        else -> null
    }

    fun validate(snapshot: RawMediaSnapshot): ValidationDecision {
        if (!snapshot.isReadable) {
            return ValidationDecision.Rejected("File cannot be opened or permission was denied.")
        }
        if (snapshot.fileSizeBytes == 0L) {
            return ValidationDecision.Rejected("File is empty (0 bytes).")
        }
        val kind = snapshot.mediaKind
            ?: return ValidationDecision.Rejected("Unsupported media format (${snapshot.mimeType}).")

        when (kind) {
            MediaKind.VIDEO -> {
                if (snapshot.durationMs <= 0L) {
                    return ValidationDecision.Rejected("Video clip has zero or unreadable duration.")
                }
                if (snapshot.width <= 0 || snapshot.height <= 0) {
                    return ValidationDecision.Rejected("Video stream has invalid dimensions.")
                }
                if (maxOf(snapshot.width, snapshot.height) > MAX_ABSOLUTE_EDGE_PX) {
                    return ValidationDecision.Rejected(
                        "Resolution ${snapshot.width}x${snapshot.height} exceeds safe device hardware decoder limits.",
                    )
                }
            }

            MediaKind.AUDIO -> {
                if (snapshot.durationMs <= 0L) {
                    return ValidationDecision.Rejected("Audio track has zero or unreadable duration.")
                }
                if (!snapshot.hasAudio) {
                    return ValidationDecision.Rejected("File contains no decodable audio stream.")
                }
            }

            MediaKind.IMAGE -> {
                if (snapshot.width <= 0 || snapshot.height <= 0) {
                    return ValidationDecision.Rejected("Image could not be decoded.")
                }
                if (maxOf(snapshot.width, snapshot.height) > MAX_ABSOLUTE_EDGE_PX) {
                    return ValidationDecision.Rejected(
                        "Image resolution ${snapshot.width}x${snapshot.height} exceeds safe texture limits.",
                    )
                }
            }
        }

        val warnings = buildList {
            if (kind != MediaKind.AUDIO && maxOf(snapshot.width, snapshot.height) > MAX_SAFE_LONG_EDGE_PX) {
                add("Above 4K (${snapshot.width}x${snapshot.height}) — preview may drop frames on mid-range GPUs")
            }
            val fps = snapshot.frameRate
            if (kind == MediaKind.VIDEO && fps != null && fps > MAX_SAFE_FPS) {
                add("${fps.toInt()} fps source will conform to project timeline frame rate")
            }
            if (!snapshot.hasPersistedPermission) {
                add("Session URI access (re-link if revoked after reboot)")
            }
        }

        return if (warnings.isEmpty()) {
            ValidationDecision.Accepted(status = ImportValidationStatus.VALID, note = null)
        } else {
            ValidationDecision.Accepted(
                status = ImportValidationStatus.WARNING,
                note = warnings.joinToString(" · "),
            )
        }
    }
}
