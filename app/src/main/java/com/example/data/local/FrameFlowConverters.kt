package com.example.data.local

import androidx.room.TypeConverter
import com.example.domain.model.ClipKind
import com.example.domain.model.ImportValidationStatus
import com.example.domain.model.MediaKind
import com.example.domain.model.OverlayFontFamily
import com.example.domain.model.ShaderPreset
import com.example.domain.model.TrackType
import com.example.domain.model.TransitionType

class FrameFlowConverters {
    @TypeConverter
    fun fromTrackType(value: TrackType): String = value.name

    @TypeConverter
    fun toTrackType(value: String): TrackType =
        TrackType.entries.firstOrNull { it.name == value } ?: TrackType.VIDEO

    @TypeConverter
    fun fromClipKind(value: ClipKind): String = value.name

    @TypeConverter
    fun toClipKind(value: String): ClipKind =
        ClipKind.entries.firstOrNull { it.name == value } ?: ClipKind.MEDIA

    @TypeConverter
    fun fromOverlayFontFamily(value: OverlayFontFamily): String = value.name

    @TypeConverter
    fun toOverlayFontFamily(value: String): OverlayFontFamily =
        OverlayFontFamily.entries.firstOrNull { it.name == value } ?: OverlayFontFamily.DISPLAY

    @TypeConverter
    fun fromShaderPreset(value: ShaderPreset): String = value.name

    @TypeConverter
    fun toShaderPreset(value: String): ShaderPreset =
        ShaderPreset.fromNameOrDefault(value)

    @TypeConverter
    fun fromTransitionType(value: TransitionType): String = value.name

    @TypeConverter
    fun toTransitionType(value: String): TransitionType =
        TransitionType.entries.firstOrNull { it.name == value } ?: TransitionType.CUT

    @TypeConverter
    fun fromMediaKind(value: MediaKind): String = value.name

    @TypeConverter
    fun toMediaKind(value: String): MediaKind =
        MediaKind.entries.firstOrNull { it.name == value } ?: MediaKind.VIDEO

    @TypeConverter
    fun fromImportValidationStatus(value: ImportValidationStatus): String = value.name

    @TypeConverter
    fun toImportValidationStatus(value: String): ImportValidationStatus =
        ImportValidationStatus.entries.firstOrNull { it.name == value }
            ?: ImportValidationStatus.VALID
}
