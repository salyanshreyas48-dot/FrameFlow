package com.example.ui.projects

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.StudioActionPill
import com.example.ui.components.StudioHairlineDivider
import com.example.ui.theme.FrameFlowThemeTokens
import com.example.ui.theme.StudioTextStyles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private data class LocalStorageSnapshot(
    val exportCacheBytes: Long = 0L,
    val voiceoverBytes: Long = 0L,
    val databaseBytes: Long = 0L,
) {
    val totalBytes: Long
        get() = exportCacheBytes + voiceoverBytes + databaseBytes
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StorageInfoSheet(
    projectCount: Int,
    totalClipCount: Int,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val colors = FrameFlowThemeTokens.colors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var snapshot by remember { mutableStateOf(LocalStorageSnapshot()) }
    var cacheClearedBanner by remember { mutableStateOf(false) }

    suspend fun refreshStats() {
        snapshot = withContext(Dispatchers.IO) {
            readLocalStorageStats(context)
        }
    }

    LaunchedEffect(Unit) {
        refreshStats()
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = colors.obsidian,
        contentColor = colors.textPrimary,
        scrimColor = Color.Black.copy(alpha = 0.72f),
        dragHandle = {
            Box(
                modifier = Modifier
                    .padding(top = 12.dp, bottom = 8.dp)
                    .size(width = 36.dp, height = 3.dp)
                    .clip(RoundedCornerShape(999.dp))
                    .background(colors.hairlineStrong),
            )
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp)
                .testTag("storage_info_sheet"),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.storage_sheet_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = stringResource(R.string.storage_sheet_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("close_storage_sheet_button"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = stringResource(R.string.action_close),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }

            // Summary strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.charcoal)
                    .border(0.75.dp, colors.hairline, RoundedCornerShape(10.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StorageStatColumn(
                    label = "APP DATA",
                    value = Formatter.formatShortFileSize(context, snapshot.totalBytes),
                    valueColor = colors.cyan,
                )
                StorageStatColumn(
                    label = "PROJECTS",
                    value = projectCount.toString(),
                    valueColor = colors.textPrimary,
                )
                StorageStatColumn(
                    label = "CLIPS",
                    value = totalClipCount.toString(),
                    valueColor = colors.textPrimary,
                )
            }

            // Breakdown rows
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.charcoal)
                    .border(0.75.dp, colors.hairline, RoundedCornerShape(10.dp)),
            ) {
                StorageBreakdownRow(
                    icon = Icons.Outlined.Folder,
                    accent = colors.videoAccent,
                    title = "Timelines & Undo Vault",
                    value = Formatter.formatShortFileSize(context, snapshot.databaseBytes),
                )
                StudioHairlineDivider(modifier = Modifier.fillMaxWidth())
                StorageBreakdownRow(
                    icon = Icons.Outlined.GraphicEq,
                    accent = colors.audioAccent,
                    title = "Recorded Voiceovers",
                    value = Formatter.formatShortFileSize(context, snapshot.voiceoverBytes),
                )
                StudioHairlineDivider(modifier = Modifier.fillMaxWidth())
                StorageBreakdownRow(
                    icon = Icons.Outlined.Movie,
                    accent = colors.overlayAccent,
                    title = "Temporary Export Cache",
                    value = Formatter.formatShortFileSize(context, snapshot.exportCacheBytes),
                )
            }

            // Offline privacy pill
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(colors.trueBlack)
                    .border(0.5.dp, colors.hairline, RoundedCornerShape(8.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Outlined.Lock,
                    contentDescription = null,
                    tint = colors.audioAccent,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = "100% offline · Zero cloud sync, accounts, or analytics",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.textSecondary,
                )
            }

            if (cacheClearedBanner) {
                Text(
                    text = stringResource(R.string.storage_cache_cleared),
                    style = StudioTextStyles.ChipLabel,
                    color = colors.audioAccent,
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            StudioActionPill(
                onClick = {
                    scope.launch {
                        withContext(Dispatchers.IO) {
                            File(context.cacheDir, "exports").deleteRecursively()
                        }
                        cacheClearedBanner = true
                        refreshStats()
                    }
                },
                enabled = snapshot.exportCacheBytes > 0L,
                containerColor = colors.charcoal,
                contentColor = colors.textPrimary,
                border = BorderStroke(0.75.dp, colors.hairlineStrong),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("clear_export_cache_button"),
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteSweep,
                    contentDescription = null,
                    tint = if (snapshot.exportCacheBytes > 0L) colors.cyan else colors.textTertiary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = stringResource(R.string.storage_clear_cache),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

@Composable
private fun StorageStatColumn(
    label: String,
    value: String,
    valueColor: Color,
) {
    val colors = FrameFlowThemeTokens.colors
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = label,
            style = StudioTextStyles.BadgeMetric,
            color = colors.textTertiary,
        )
        Text(
            text = value,
            style = StudioTextStyles.Timecode,
            color = valueColor,
        )
    }
}

@Composable
private fun StorageBreakdownRow(
    icon: ImageVector,
    accent: Color,
    title: String,
    value: String,
) {
    val colors = FrameFlowThemeTokens.colors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(RoundedCornerShape(7.dp))
                    .background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(15.dp),
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textPrimary,
            )
        }
        Text(
            text = value,
            style = StudioTextStyles.Timecode,
            color = colors.textSecondary,
        )
    }
}

private fun readLocalStorageStats(context: Context): LocalStorageSnapshot {
    val exportCacheDir = File(context.cacheDir, "exports")
    val voiceoverDir = File(context.filesDir, "voiceovers")
    val dbFile = context.getDatabasePath("frameflow_offline.db")
    val dbWal = File(dbFile.path + "-wal")
    val dbShm = File(dbFile.path + "-shm")

    return LocalStorageSnapshot(
        exportCacheBytes = directorySizeBytes(exportCacheDir),
        voiceoverBytes = directorySizeBytes(voiceoverDir),
        databaseBytes = fileLengthSafe(dbFile) + fileLengthSafe(dbWal) + fileLengthSafe(dbShm),
    )
}

private fun directorySizeBytes(dir: File): Long {
    if (!dir.exists()) return 0L
    return dir.walkTopDown()
        .filter { it.isFile }
        .sumOf { it.length() }
}

private fun fileLengthSafe(file: File): Long =
    if (file.exists() && file.isFile) file.length() else 0L
