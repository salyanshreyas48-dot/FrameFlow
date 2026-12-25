package com.example.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.VolumeOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.model.ClipKind
import com.example.domain.model.TimelineClip
import com.example.domain.model.TrackType
import com.example.ui.theme.FrameFlowThemeTokens
import java.util.Locale
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private val GAIN_DETENTS = listOf(
    RulerDetent(0.5f, "100%"),
)

private fun formatVolumeDb(gain: Float, isMuted: Boolean): String {
    if (isMuted || gain <= 0.005f) return "-∞ dB"
    val db = 20.0 * log10(gain.toDouble())
    return if (db >= -0.05 && db <= 0.05) {
        "0.0 dB"
    } else {
        val sign = if (db > 0) "+" else ""
        "$sign${String.format(Locale.US, "%.1f", db)} dB"
    }
}

@Composable
fun AudioSheet(
    clip: TimelineClip,
    ownerTrackType: TrackType?,
    enabled: Boolean,
    onDraftChange: (TimelineClip) -> Unit,
    onConfirm: (TimelineClip) -> Unit,
    onApplyToAll: (TimelineClip) -> Unit,
    onExtractAudio: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    var draftClip by remember(clip.id) { mutableStateOf(clip) }

    LaunchedEffect(draftClip) {
        onDraftChange(draftClip)
    }

    val maxFadeMs = minOf(5_000L, draftClip.durationMs).coerceAtLeast(250L)
    val canExtractAudio = enabled &&
        ownerTrackType == TrackType.VIDEO &&
        draftClip.clipKind == ClipKind.MEDIA

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(colors.obsidian)
            .testTag("audio_contextual_sheet"),
    ) {
        ContextualSheetHeader(
            title = stringResource(R.string.sheet_title_audio),
            enabled = enabled,
            onReset = {
                draftClip = draftClip.copy(
                    volume = 1.0f,
                    fadeInMs = 0L,
                    fadeOutMs = 0L,
                    isMuted = false,
                )
            },
            onConfirm = { onConfirm(draftClip) },
            testTagPrefix = "audio_sheet",
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            // Master Gain (0%..200%, 100% detent, live dB readout)
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.audio_master_gain),
                        style = ContextualSheetTitleStyle.copy(fontSize = 11.5.sp),
                        color = colors.textSecondary,
                    )
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = if (draftClip.isMuted) "0%" else "${(draftClip.volume * 100f).roundToInt()}%",
                            style = ContextualTabularValueStyle,
                            color = if (draftClip.isMuted) colors.textTertiary else colors.audioAccent,
                            modifier = Modifier.testTag("audio_gain_percent_text"),
                        )
                        Text(
                            text = formatVolumeDb(draftClip.volume, draftClip.isMuted),
                            style = ContextualMicroTickStyle.copy(fontSize = 10.5.sp),
                            color = colors.textTertiary,
                            modifier = Modifier.testTag("audio_gain_db_text"),
                        )
                    }
                }

                PrecisionRulerSlider(
                    fraction = (draftClip.volume / 2.0f).coerceIn(0f, 1f),
                    onFractionChange = { f ->
                        val nextGain = (f * 2.0f).coerceIn(0f, 2f)
                        draftClip = draftClip.copy(
                            volume = nextGain,
                            isMuted = if (nextGain > 0f && draftClip.isMuted) false else draftClip.isMuted,
                        )
                    },
                    enabled = enabled,
                    tickCount = 40,
                    detents = GAIN_DETENTS,
                    accentColor = colors.audioAccent,
                    testTag = "audio_master_gain_ruler",
                )
            }

            // Side-by-side Fade In & Fade Out duration sliders (0.0s..5.0s)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.audio_fade_in),
                            style = ContextualSheetTitleStyle.copy(fontSize = 11.sp),
                            color = colors.textSecondary,
                        )
                        Text(
                            text = "${String.format(Locale.US, "%.1f", draftClip.fadeInMs / 1000f)}s",
                            style = ContextualMicroTickStyle.copy(fontSize = 11.sp),
                            color = colors.audioAccent,
                            modifier = Modifier.testTag("audio_fade_in_text"),
                        )
                    }
                    PrecisionRulerSlider(
                        fraction = (draftClip.fadeInMs.toFloat() / maxFadeMs.toFloat()).coerceIn(0f, 1f),
                        onFractionChange = { f ->
                            val rawIn = (f * maxFadeMs).roundToLong().coerceIn(0L, 5_000L)
                            val maxIn = (draftClip.durationMs - draftClip.fadeOutMs).coerceAtLeast(0L)
                            draftClip = draftClip.copy(fadeInMs = rawIn.coerceAtMost(maxIn))
                        },
                        enabled = enabled,
                        tickCount = 20,
                        accentColor = colors.audioAccent,
                        testTag = "audio_fade_in_ruler",
                    )
                }

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = stringResource(R.string.audio_fade_out),
                            style = ContextualSheetTitleStyle.copy(fontSize = 11.sp),
                            color = colors.textSecondary,
                        )
                        Text(
                            text = "${String.format(Locale.US, "%.1f", draftClip.fadeOutMs / 1000f)}s",
                            style = ContextualMicroTickStyle.copy(fontSize = 11.sp),
                            color = colors.audioAccent,
                            modifier = Modifier.testTag("audio_fade_out_text"),
                        )
                    }
                    PrecisionRulerSlider(
                        fraction = (draftClip.fadeOutMs.toFloat() / maxFadeMs.toFloat()).coerceIn(0f, 1f),
                        onFractionChange = { f ->
                            val rawOut = (f * maxFadeMs).roundToLong().coerceIn(0L, 5_000L)
                            val maxOut = (draftClip.durationMs - draftClip.fadeInMs).coerceAtLeast(0L)
                            draftClip = draftClip.copy(fadeOutMs = rawOut.coerceAtMost(maxOut))
                        },
                        enabled = enabled,
                        tickCount = 20,
                        accentColor = colors.audioAccent,
                        testTag = "audio_fade_out_ruler",
                    )
                }
            }

            // Quick toggle / action chips: Mute Clip | Apply to All Clips | Extract Audio
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ContextualPillChip(
                    label = stringResource(R.string.audio_mute_clip),
                    selected = draftClip.isMuted,
                    enabled = enabled,
                    accentColor = colors.cyan,
                    onClick = { draftClip = draftClip.copy(isMuted = !draftClip.isMuted) },
                    leadingIcon = {
                        Icon(
                            imageVector = if (draftClip.isMuted) {
                                Icons.AutoMirrored.Outlined.VolumeOff
                            } else {
                                Icons.AutoMirrored.Outlined.VolumeUp
                            },
                            contentDescription = null,
                            tint = if (draftClip.isMuted) colors.cyan else colors.textSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    },
                    modifier = Modifier.testTag("audio_mute_clip_chip"),
                )

                ContextualPillChip(
                    label = stringResource(R.string.audio_apply_all),
                    selected = false,
                    enabled = enabled,
                    accentColor = colors.audioAccent,
                    onClick = { onApplyToAll(draftClip) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.DoneAll,
                            contentDescription = null,
                            tint = colors.audioAccent,
                            modifier = Modifier.size(14.dp),
                        )
                    },
                    modifier = Modifier.testTag("audio_apply_all_chip"),
                )

                ContextualPillChip(
                    label = stringResource(R.string.audio_extract),
                    selected = false,
                    enabled = canExtractAudio,
                    accentColor = colors.audioAccent,
                    onClick = { onExtractAudio(draftClip.id) },
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Outlined.LibraryMusic,
                            contentDescription = null,
                            tint = if (canExtractAudio) colors.audioAccent else colors.textTertiary,
                            modifier = Modifier.size(14.dp),
                        )
                    },
                    modifier = Modifier.testTag("audio_extract_chip"),
                )
            }
        }
    }
}
