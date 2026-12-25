package com.example.ui.projects

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.FrameRatePreset
import com.example.domain.model.TimelineProject
import com.example.ui.components.StudioActionPill
import com.example.ui.theme.FrameFlowThemeTokens
import com.example.ui.theme.StudioTextStyles

@Composable
fun CreateProjectDialog(
    initialAspectRatio: AspectRatioPreset = AspectRatioPreset.PORTRAIT_9_16,
    onDismiss: () -> Unit,
    onCreate: (title: String, aspectRatio: AspectRatioPreset, targetFps: FrameRatePreset) -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    var title by rememberSaveable { mutableStateOf("") }
    var selectedRatio by rememberSaveable { mutableStateOf(initialAspectRatio) }
    var selectedFps by rememberSaveable { mutableStateOf(FrameRatePreset.FPS_30) }
    var showNameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.obsidian,
        titleContentColor = colors.textPrimary,
        textContentColor = colors.textSecondary,
        shape = RoundedCornerShape(14.dp),
        title = {
            Text(
                text = stringResource(R.string.dialog_create_project_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = {
                        title = it
                        if (showNameError && it.isNotBlank()) showNameError = false
                    },
                    label = { Text(stringResource(R.string.field_project_name_label)) },
                    placeholder = { Text(stringResource(R.string.field_project_name_placeholder)) },
                    singleLine = true,
                    isError = showNameError,
                    supportingText = if (showNameError) {
                        { Text(stringResource(R.string.error_empty_project_name)) }
                    } else {
                        null
                    },
                    shape = RoundedCornerShape(10.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = colors.cyan,
                        unfocusedBorderColor = colors.hairline,
                        focusedContainerColor = colors.charcoal,
                        unfocusedContainerColor = colors.charcoal,
                        focusedLabelColor = colors.cyan,
                        unfocusedLabelColor = colors.textSecondary,
                        focusedTextColor = colors.textPrimary,
                        unfocusedTextColor = colors.textPrimary,
                        cursorColor = colors.cyan,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("project_title_input"),
                )

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.field_aspect_ratio_label).uppercase(),
                        style = StudioTextStyles.BadgeMetric,
                        color = colors.textSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AspectRatioPreset.entries.forEach { preset ->
                            AspectRatioOptionCard(
                                preset = preset,
                                selected = preset == selectedRatio,
                                onClick = { selectedRatio = preset },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("aspect_ratio_${preset.name}"),
                            )
                        }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = stringResource(R.string.field_fps_label).uppercase(),
                        style = StudioTextStyles.BadgeMetric,
                        color = colors.textSecondary,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FrameRatePreset.entries.forEach { fpsPreset ->
                            val selected = fpsPreset == selectedFps
                            val shape = RoundedCornerShape(8.dp)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(shape)
                                    .background(if (selected) colors.cyanMuted else colors.charcoal)
                                    .border(
                                        width = if (selected) 1.dp else 0.75.dp,
                                        color = if (selected) colors.cyan else colors.hairline,
                                        shape = shape,
                                    )
                                    .clickable { selectedFps = fpsPreset }
                                    .padding(vertical = 11.dp, horizontal = 6.dp)
                                    .testTag("fps_preset_${fpsPreset.fps}"),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = fpsPreset.label,
                                    style = StudioTextStyles.ChipLabel,
                                    color = if (selected) colors.cyan else colors.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            StudioActionPill(
                onClick = {
                    val trimmed = title.trim()
                    if (trimmed.isEmpty()) {
                        showNameError = true
                    } else {
                        onCreate(trimmed, selectedRatio, selectedFps)
                    }
                },
                containerColor = colors.cyan,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                minHeight = 36.dp,
                horizontalPadding = 18.dp,
                modifier = Modifier.testTag("confirm_create_project_button"),
            ) {
                Text(
                    text = stringResource(R.string.action_create),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        dismissButton = {
            StudioActionPill(
                onClick = onDismiss,
                containerColor = colors.charcoal,
                contentColor = colors.textSecondary,
                border = BorderStroke(0.75.dp, colors.hairline),
                minHeight = 36.dp,
                horizontalPadding = 14.dp,
                modifier = Modifier.testTag("cancel_create_project_button"),
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Composable
private fun AspectRatioOptionCard(
    preset: AspectRatioPreset,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    val shape = RoundedCornerShape(8.dp)
    val frameColor = if (selected) colors.cyan else colors.textSecondary

    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) colors.cyanMuted else colors.charcoal)
            .border(
                width = if (selected) 1.dp else 0.75.dp,
                color = if (selected) colors.cyan else colors.hairline,
                shape = shape,
            )
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier.size(26.dp),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .then(
                        if (preset.aspectFloat >= 1f) {
                            Modifier
                                .width(22.dp)
                                .aspectRatio(preset.aspectFloat)
                        } else {
                            Modifier
                                .height(22.dp)
                                .aspectRatio(preset.aspectFloat)
                        },
                    )
                    .background(
                        color = frameColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(2.dp),
                    )
                    .border(
                        width = 1.dp,
                        color = frameColor.copy(alpha = 0.85f),
                        shape = RoundedCornerShape(2.dp),
                    ),
            )
        }
        Text(
            text = preset.ratioLabel,
            style = StudioTextStyles.ChipLabel,
            color = if (selected) colors.cyan else colors.textPrimary,
            maxLines = 1,
        )
    }
}

@Composable
fun RenameProjectDialog(
    project: TimelineProject,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    var title by rememberSaveable(project.id) { mutableStateOf(project.title) }
    var showNameError by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.obsidian,
        shape = RoundedCornerShape(14.dp),
        title = {
            Text(
                text = stringResource(R.string.dialog_rename_project_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
        },
        text = {
            OutlinedTextField(
                value = title,
                onValueChange = {
                    title = it
                    if (showNameError && it.isNotBlank()) showNameError = false
                },
                label = { Text(stringResource(R.string.field_project_name_label)) },
                singleLine = true,
                isError = showNameError,
                supportingText = if (showNameError) {
                    { Text(stringResource(R.string.error_empty_project_name)) }
                } else {
                    null
                },
                shape = RoundedCornerShape(10.dp),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = colors.cyan,
                    unfocusedBorderColor = colors.hairline,
                    focusedContainerColor = colors.charcoal,
                    unfocusedContainerColor = colors.charcoal,
                    focusedLabelColor = colors.cyan,
                    unfocusedLabelColor = colors.textSecondary,
                    focusedTextColor = colors.textPrimary,
                    unfocusedTextColor = colors.textPrimary,
                    cursorColor = colors.cyan,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("rename_project_input"),
            )
        },
        confirmButton = {
            StudioActionPill(
                onClick = {
                    val trimmed = title.trim()
                    if (trimmed.isEmpty()) {
                        showNameError = true
                    } else {
                        onConfirm(trimmed)
                    }
                },
                containerColor = colors.cyan,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                minHeight = 36.dp,
                horizontalPadding = 18.dp,
                modifier = Modifier.testTag("confirm_rename_project_button"),
            ) {
                Text(
                    text = stringResource(R.string.action_save),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        dismissButton = {
            StudioActionPill(
                onClick = onDismiss,
                containerColor = colors.charcoal,
                contentColor = colors.textSecondary,
                border = BorderStroke(0.75.dp, colors.hairline),
                minHeight = 36.dp,
                horizontalPadding = 14.dp,
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}

@Composable
fun DeleteProjectDialog(
    project: TimelineProject,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = colors.obsidian,
        shape = RoundedCornerShape(14.dp),
        title = {
            Text(
                text = stringResource(R.string.dialog_delete_project_title),
                style = MaterialTheme.typography.titleLarge,
                color = colors.textPrimary,
            )
        },
        text = {
            Text(
                text = stringResource(R.string.dialog_delete_project_body, project.title),
                style = MaterialTheme.typography.bodyMedium,
                color = colors.textSecondary,
            )
        },
        confirmButton = {
            StudioActionPill(
                onClick = onConfirmDelete,
                containerColor = MaterialTheme.colorScheme.error,
                contentColor = colors.textPrimary,
                minHeight = 36.dp,
                horizontalPadding = 18.dp,
                modifier = Modifier.testTag("confirm_delete_project_button"),
            ) {
                Text(
                    text = stringResource(R.string.action_delete),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
        dismissButton = {
            StudioActionPill(
                onClick = onDismiss,
                containerColor = colors.charcoal,
                contentColor = colors.textSecondary,
                border = BorderStroke(0.75.dp, colors.hairline),
                minHeight = 36.dp,
                horizontalPadding = 14.dp,
            ) {
                Text(
                    text = stringResource(R.string.action_cancel),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        },
    )
}
