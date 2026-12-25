package com.example.ui.editor

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HighQuality
import androidx.compose.material.icons.rounded.IosShare
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.FrameRatePreset
import com.example.domain.model.TimelineState
import com.example.media.DeviceExportCapabilities
import com.example.media.ExportCodecPreset
import com.example.media.ExportJobState
import com.example.media.ExportQualityPreset
import com.example.media.ExportResolutionPreset
import com.example.media.computeBitrateBps
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExportSheet(
    timeline: TimelineState,
    hasPlayableComposition: Boolean,
    capabilities: DeviceExportCapabilities,
    exportState: ExportJobState,
    onStartExport: (ExportResolutionPreset, FrameRatePreset, ExportQualityPreset, ExportCodecPreset) -> Unit,
    onCancelExport: () -> Unit,
    onDismissResult: () -> Unit,
    onDismissSheet: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    val initialRes = remember(capabilities) {
        when {
            capabilities.isResolutionSupported(ExportResolutionPreset.RES_1080P) -> ExportResolutionPreset.RES_1080P
            else -> ExportResolutionPreset.RES_720P
        }
    }
    var selectedResolution by remember(capabilities) { mutableStateOf(initialRes) }
    var selectedFps by remember(timeline.project.targetFps, capabilities, selectedResolution) {
        val projectFps = timeline.project.targetFps
        mutableStateOf(
            if (capabilities.isFpsSupported(projectFps, selectedResolution)) {
                projectFps
            } else {
                FrameRatePreset.FPS_30
            },
        )
    }
    var selectedQuality by remember { mutableStateOf(ExportQualityPreset.STANDARD) }
    var selectedCodec by remember { mutableStateOf(ExportCodecPreset.H264_AVC) }

    val (outW, outH) = selectedResolution.dimensionsFor(timeline.project.aspectRatio)
    val bitrateBps = computeBitrateBps(selectedResolution, selectedFps, selectedQuality)
    val bitrateMbps = String.format(Locale.US, "%.1f Mbps", bitrateBps / 1_000_000f)

    val durationSec = (timeline.totalDurationMs.coerceAtLeast(1000L)) / 1000f
    val estimatedBytes = (bitrateBps / 8f) * durationSec
    val formattedEstSize = Formatter.formatShortFileSize(context, estimatedBytes.toLong())

    val stat = android.os.StatFs(android.os.Environment.getDataDirectory().path)
    val availableBytes = stat.availableBlocksLong * stat.blockSizeLong
    val hasEnoughSpace = availableBytes > (estimatedBytes * 1.3).toLong()
    val formattedAvailable = Formatter.formatShortFileSize(context, availableBytes)

    val electricCyan = Color(0xFF00E5FF)

    ModalBottomSheet(
        onDismissRequest = onDismissSheet,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp)
                .testTag("export_sheet_content"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.export_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(R.string.export_sheet_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(
                    onClick = onDismissSheet,
                    modifier = Modifier.testTag("close_export_sheet_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Surface(
                shape = RoundedCornerShape(8.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.HighQuality,
                            contentDescription = null,
                            tint = electricCyan,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = capabilities.summaryLabel(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Text(
                        text = "${outW}×${outH} · $bitrateMbps",
                        style = MaterialTheme.typography.labelSmall,
                        color = electricCyan,
                    )
                }
            }

            when (exportState) {
                is ExportJobState.Running -> {
                    ExportProgressCard(
                        state = exportState,
                        onCancel = onCancelExport,
                    )
                }

                is ExportJobState.Completed -> {
                    ExportCompletedCard(
                        context = context,
                        state = exportState,
                        onDismiss = onDismissResult,
                    )
                }

                is ExportJobState.Failed -> {
                    ExportFailedCard(
                        state = exportState,
                        onRetry = {
                            onDismissResult()
                            onStartExport(selectedResolution, selectedFps, selectedQuality, selectedCodec)
                        },
                        onRetry1080p = {
                            onDismissResult()
                            selectedResolution = ExportResolutionPreset.RES_1080P
                            selectedFps = FrameRatePreset.FPS_30
                            onStartExport(ExportResolutionPreset.RES_1080P, FrameRatePreset.FPS_30, ExportQualityPreset.STANDARD, ExportCodecPreset.H264_AVC)
                        },
                        onDismiss = onDismissResult,
                    )
                }

                ExportJobState.Idle, is ExportJobState.Cancelled -> {
                    if (exportState is ExportJobState.Cancelled) {
                        Text(
                            text = "Previous export cancelled.",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }

                    Text(
                        text = stringResource(R.string.export_resolution_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ExportResolutionPreset.entries.forEach { preset ->
                            val supported = capabilities.isResolutionSupported(preset)
                            val (w, h) = preset.dimensionsFor(timeline.project.aspectRatio)
                            FilterChip(
                                selected = selectedResolution == preset,
                                enabled = supported,
                                onClick = {
                                    selectedResolution = preset
                                    if (!capabilities.isFpsSupported(selectedFps, preset)) {
                                        selectedFps = FrameRatePreset.FPS_30
                                    }
                                },
                                label = {
                                    Text(
                                        text = if (supported) {
                                            "${preset.badge} (${w}×${h})"
                                        } else {
                                            "${preset.badge} (Unsupported)"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("export_res_${preset.name}"),
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.export_fps_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FrameRatePreset.entries.forEach { fpsPreset ->
                            val supported = capabilities.isFpsSupported(fpsPreset, selectedResolution)
                            FilterChip(
                                selected = selectedFps == fpsPreset,
                                enabled = supported,
                                onClick = { selectedFps = fpsPreset },
                                label = {
                                    Text(
                                        text = if (supported) {
                                            fpsPreset.label
                                        } else {
                                            "${fpsPreset.fps} fps (N/A)"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("export_fps_${fpsPreset.fps}"),
                            )
                        }
                    }

                    Text(
                        text = stringResource(R.string.export_quality_label),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ExportQualityPreset.entries.forEach { qualityPreset ->
                            val qBps = computeBitrateBps(selectedResolution, selectedFps, qualityPreset)
                            val qMbps = String.format(Locale.US, "%.1fM", qBps / 1_000_000f)
                            FilterChip(
                                selected = selectedQuality == qualityPreset,
                                onClick = { selectedQuality = qualityPreset },
                                label = {
                                    Text(
                                        text = "${qualityPreset.label} · $qMbps",
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("export_quality_${qualityPreset.name}"),
                            )
                        }
                    }

                    Text(
                        text = "Video Codec",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ExportCodecPreset.entries.forEach { codecPreset ->
                            FilterChip(
                                selected = selectedCodec == codecPreset,
                                onClick = { selectedCodec = codecPreset },
                                label = {
                                    Text(
                                        text = codecPreset.label,
                                        style = MaterialTheme.typography.labelMedium,
                                    )
                                },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("export_codec_${codecPreset.name}"),
                            )
                        }
                    }

                    Text(
                        text = "Est. Size: $formattedEstSize · Available Storage: $formattedAvailable",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (hasEnoughSpace) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    FilledTonalButton(
                        onClick = { onStartExport(selectedResolution, selectedFps, selectedQuality, selectedCodec) },
                        enabled = hasPlayableComposition,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = electricCyan,
                            contentColor = Color.Black,
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("start_export_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.IosShare,
                            contentDescription = null,
                            tint = Color.Black,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = if (hasPlayableComposition) {
                                stringResource(R.string.export_start_button)
                            } else {
                                "Add local media clips first"
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ExportProgressCard(
    state: ExportJobState.Running,
    onCancel: () -> Unit,
) {
    val electricCyan = Color(0xFF00E5FF)
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = Color.Black,
        border = BorderStroke(1.dp, electricCyan.copy(alpha = 0.8f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("export_progress_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Movie,
                        contentDescription = null,
                        tint = electricCyan,
                    )
                    Text(
                        text = state.statusMessage,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White,
                    )
                }
                Text(
                    text = "${state.progressPercent}%",
                    style = MaterialTheme.typography.titleMedium,
                    color = electricCyan,
                )
            }

            LinearProgressIndicator(
                progress = { (state.progressPercent / 100f).coerceIn(0f, 1f) },
                color = electricCyan,
                trackColor = Color.DarkGray,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(999.dp)),
            )

            Text(
                text = "Keep FrameFlow open for fastest export & hardware encoder stability",
                style = MaterialTheme.typography.labelSmall,
                color = Color.LightGray,
            )

            state.fallbackNote?.let { note ->
                Text(
                    text = note,
                    style = MaterialTheme.typography.labelSmall,
                    color = electricCyan,
                )
            }

            OutlinedButton(
                onClick = onCancel,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f)),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("cancel_export_button"),
            ) {
                Text(stringResource(R.string.export_cancel_button))
            }
        }
    }
}

@Composable
private fun ExportCompletedCard(
    context: Context,
    state: ExportJobState.Completed,
    onDismiss: () -> Unit,
) {
    val electricCyan = Color(0xFF00E5FF)
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        border = BorderStroke(1.dp, electricCyan),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("export_completed_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = "Export completed",
                    tint = electricCyan,
                )
                Column {
                    Text(
                        text = "Saved to Movies/FrameFlow",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "${state.displayName} · ${state.widthPx}×${state.heightPx} · ${state.fps}fps · ${
                            Formatter.formatShortFileSize(context, state.fileSizeBytes)
                        }",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (state.usedCodecFallback) {
                Text(
                    text = stringResource(R.string.export_fallback_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = {
                        val intent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(Uri.parse(state.outputUri), "video/mp4")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching { context.startActivity(intent) }
                    },
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = electricCyan,
                        contentColor = Color.Black,
                    ),
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        tint = Color.Black,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.export_open_video_button))
                }

                OutlinedButton(
                    onClick = {
                        val shareIntent = Intent(Intent.ACTION_SEND).apply {
                            type = "video/mp4"
                            putExtra(Intent.EXTRA_STREAM, Uri.parse(state.outputUri))
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        }
                        runCatching {
                            context.startActivity(Intent.createChooser(shareIntent, state.displayName))
                        }
                    },
                    modifier = Modifier.weight(1f),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.export_share_video_button))
                }
            }

            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Export Another")
            }
        }
    }
}

@Composable
private fun ExportFailedCard(
    state: ExportJobState.Failed,
    onRetry: () -> Unit,
    onRetry1080p: () -> Unit,
    onDismiss: () -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.errorContainer,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("export_failed_card"),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.ErrorOutline,
                    contentDescription = "Export error",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    text = state.reason,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                FilledTonalButton(
                    onClick = onRetry,
                    modifier = Modifier.weight(1f),
                ) {
                    Text(stringResource(R.string.export_retry_button))
                }
                FilledTonalButton(
                    onClick = onRetry1080p,
                    modifier = Modifier.weight(1f),
                ) {
                    Text("Retry at 1080p")
                }
            }
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(stringResource(R.string.action_close))
            }
        }
    }
}
