package com.example.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import com.example.domain.model.ClipKind
import com.example.domain.model.ImportValidationStatus
import com.example.domain.model.MediaKind
import com.example.domain.model.OverlayFontFamily
import com.example.domain.model.ShaderPreset
import com.example.domain.model.TrackType
import com.example.domain.model.TransitionType

@Entity(tableName = "projects")
data class ProjectEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val title: String,
    @ColumnInfo(name = "aspect_ratio_name") val aspectRatioName: String,
    @ColumnInfo(name = "target_fps") val targetFps: Int,
    @ColumnInfo(name = "playhead_ms") val playheadMs: Long = 0L,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms") val updatedAtMs: Long,
    @ColumnInfo(name = "global_effects_json") val globalEffectsJson: String = "",
)

@Entity(
    tableName = "tracks",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["project_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["project_id"])],
)
data class TrackEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "project_id") val projectId: Long,
    val type: TrackType,
    val label: String,
    @ColumnInfo(name = "order_index") val orderIndex: Int,
    @ColumnInfo(name = "is_muted") val isMuted: Boolean = false,
    @ColumnInfo(name = "is_locked") val isLocked: Boolean = false,
    @ColumnInfo(name = "is_hidden") val isHidden: Boolean = false,
    @ColumnInfo(name = "is_solo") val isSolo: Boolean = false,
)

@Entity(
    tableName = "clips",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["project_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["track_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["project_id"]),
        Index(value = ["track_id"]),
    ],
)
data class ClipEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "project_id") val projectId: Long,
    @ColumnInfo(name = "track_id") val trackId: Long,
    @ColumnInfo(name = "source_uri") val sourceUri: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "start_time_ms") val startTimeMs: Long,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    @ColumnInfo(name = "source_duration_ms") val sourceDurationMs: Long = durationMs,
    @ColumnInfo(name = "trim_start_ms") val trimStartMs: Long = 0L,
    @ColumnInfo(name = "trim_end_ms") val trimEndMs: Long = durationMs,
    val speed: Float = 1.0f,
    val volume: Float = 1.0f,
    @ColumnInfo(name = "fade_in_ms") val fadeInMs: Long = 0L,
    @ColumnInfo(name = "fade_out_ms") val fadeOutMs: Long = 0L,
    @ColumnInfo(name = "order_index") val orderIndex: Int,
    @ColumnInfo(name = "clip_kind") val clipKind: ClipKind = ClipKind.MEDIA,
    @ColumnInfo(name = "overlay_text") val overlayText: String = "",
    @ColumnInfo(name = "overlay_font_family") val overlayFontFamily: OverlayFontFamily = OverlayFontFamily.DISPLAY,
    @ColumnInfo(name = "overlay_font_size_sp") val overlayFontSizeSp: Float = 28f,
    @ColumnInfo(name = "overlay_text_color_argb") val overlayTextColorArgb: Long = 0xFFF1F5F9L,
    @ColumnInfo(name = "overlay_bg_color_argb") val overlayBgColorArgb: Long = 0xCC0D1219L,
    @ColumnInfo(name = "overlay_bg_pill_enabled") val overlayBgPillEnabled: Boolean = true,
    @ColumnInfo(name = "overlay_pos_x") val overlayPosX: Float = 0.5f,
    @ColumnInfo(name = "overlay_pos_y") val overlayPosY: Float = 0.5f,
    @ColumnInfo(name = "overlay_scale") val overlayScale: Float = 1.0f,
    @ColumnInfo(name = "overlay_rotation_deg") val overlayRotationDeg: Float = 0.0f,
    val brightness: Float = 0.0f,
    val contrast: Float = 0.0f,
    val saturation: Float = 0.0f,
    @ColumnInfo(name = "shader_preset") val shaderPreset: ShaderPreset = ShaderPreset.NONE,
    @ColumnInfo(name = "shader_intensity") val shaderIntensity: Float = 0.75f,
    @ColumnInfo(name = "is_muted") val isMuted: Boolean = false,
    @ColumnInfo(name = "keep_pitch") val keepPitch: Boolean = true,
    @ColumnInfo(name = "speed_curve_preset") val speedCurvePreset: String = "NONE",
    @ColumnInfo(name = "speed_curve_points") val speedCurvePoints: String = "",
    val exposure: Float = 0.0f,
    val highlights: Float = 0.0f,
    val shadows: Float = 0.0f,
    val temperature: Float = 0.0f,
    val tint: Float = 0.0f,
    val sharpness: Float = 0.0f,
    val vignette: Float = 0.0f,
    val opacity: Float = 1.0f,
    val blur: Float = 0.0f,
    @ColumnInfo(name = "keyframes_json") val keyframesJson: String = "",
    @ColumnInfo(name = "mask_shape") val maskShape: String = "NONE",
    @ColumnInfo(name = "mask_center_x") val maskCenterX: Float = 0.5f,
    @ColumnInfo(name = "mask_center_y") val maskCenterY: Float = 0.5f,
    @ColumnInfo(name = "mask_width") val maskWidth: Float = 0.56f,
    @ColumnInfo(name = "mask_height") val maskHeight: Float = 0.56f,
    @ColumnInfo(name = "mask_rotation_deg") val maskRotationDeg: Float = 0.0f,
    @ColumnInfo(name = "mask_feather") val maskFeather: Float = 0.08f,
    @ColumnInfo(name = "mask_corner_radius") val maskCornerRadius: Float = 0.16f,
    @ColumnInfo(name = "mask_inverted") val maskInverted: Boolean = false,
    @ColumnInfo(name = "text_style_json") val textStyleJson: String = "",
    @ColumnInfo(name = "effects_json") val effectsJson: String = "",
)

@Entity(
    tableName = "transitions",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["project_id"],
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = TrackEntity::class,
            parentColumns = ["id"],
            childColumns = ["track_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [
        Index(value = ["project_id"]),
        Index(value = ["track_id"]),
    ],
)
data class TransitionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "project_id") val projectId: Long,
    @ColumnInfo(name = "track_id") val trackId: Long,
    @ColumnInfo(name = "from_clip_id") val fromClipId: Long,
    @ColumnInfo(name = "to_clip_id") val toClipId: Long,
    val type: TransitionType,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
)

@Entity(
    tableName = "project_snapshots",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["project_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["project_id"])],
)
data class ProjectSnapshotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "project_id") val projectId: Long,
    @ColumnInfo(name = "revision_index") val revisionIndex: Int,
    val label: String,
    @ColumnInfo(name = "timeline_json") val timelineJson: String,
    @ColumnInfo(name = "is_active") val isActive: Boolean,
    @ColumnInfo(name = "created_at_ms") val createdAtMs: Long,
)

data class TrackWithDetails(
    @Embedded val track: TrackEntity,
    @Relation(
        parentColumn = "id",
        entityColumn = "track_id",
    )
    val clips: List<ClipEntity>,
    @Relation(
        parentColumn = "id",
        entityColumn = "track_id",
    )
    val transitions: List<TransitionEntity>,
)

data class ProjectWithTimeline(
    @Embedded val project: ProjectEntity,
    @Relation(
        entity = TrackEntity::class,
        parentColumn = "id",
        entityColumn = "project_id",
    )
    val tracks: List<TrackWithDetails>,
    @Relation(
        parentColumn = "id",
        entityColumn = "project_id",
    )
    val snapshots: List<ProjectSnapshotEntity>,
)

@Entity(
    tableName = "media_assets",
    foreignKeys = [
        ForeignKey(
            entity = ProjectEntity::class,
            parentColumns = ["id"],
            childColumns = ["project_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["project_id"])],
)
data class MediaAssetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    @ColumnInfo(name = "project_id") val projectId: Long,
    val uri: String,
    @ColumnInfo(name = "display_name") val displayName: String,
    @ColumnInfo(name = "media_kind") val mediaKind: MediaKind,
    @ColumnInfo(name = "mime_type") val mimeType: String,
    @ColumnInfo(name = "duration_ms") val durationMs: Long,
    val width: Int,
    val height: Int,
    @ColumnInfo(name = "rotation_degrees") val rotationDegrees: Int,
    @ColumnInfo(name = "frame_rate") val frameRate: Float?,
    @ColumnInfo(name = "has_audio") val hasAudio: Boolean,
    @ColumnInfo(name = "file_size_bytes") val fileSizeBytes: Long,
    @ColumnInfo(name = "thumbnail_path") val thumbnailPath: String?,
    @ColumnInfo(name = "has_persisted_permission") val hasPersistedPermission: Boolean,
    @ColumnInfo(name = "validation_status") val validationStatus: ImportValidationStatus,
    @ColumnInfo(name = "validation_note") val validationNote: String?,
    @ColumnInfo(name = "imported_at_ms") val importedAtMs: Long,
)

