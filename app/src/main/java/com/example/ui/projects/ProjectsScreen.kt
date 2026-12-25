package com.example.ui.projects

import android.text.format.DateUtils
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.TimelineProject
import com.example.ui.components.StudioGlassBadge
import com.example.ui.components.StudioHairlineDivider
import com.example.ui.components.StudioSelectChip
import com.example.ui.components.studioPressScale
import com.example.ui.theme.FrameFlowThemeTokens
import com.example.ui.theme.StudioTextStyles
import com.example.ui.util.formatCompactDuration
import com.example.ui.util.resolutionTag

@Composable
fun ProjectsScreen(
    viewModel: ProjectsViewModel,
    onOpenProject: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val copySuffix = stringResource(R.string.duplicate_suffix)
    val colors = FrameFlowThemeTokens.colors
    var selectedQuickRatio by rememberSaveable { mutableStateOf(AspectRatioPreset.PORTRAIT_9_16) }

    LaunchedEffect(Unit) {
        viewModel.events.collect { event ->
            when (event) {
                is ProjectsEvent.OpenProject -> onOpenProject(event.projectId)
            }
        }
    }

    val navBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(colors.trueBlack),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 960.dp),
        ) {
            // Compact Obsidian top bar respecting status bar / notch safe area
            ProjectsTopBar(
                onOpenStorage = viewModel::showStorageSheet,
                modifier = Modifier
                    .fillMaxWidth()
                    .background(colors.trueBlack)
                    .windowInsetsPadding(WindowInsets.statusBars),
            )
            StudioHairlineDivider(modifier = Modifier.fillMaxWidth())

            when (val state = uiState) {
                is ProjectsUiState.Loading -> {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            color = colors.cyan,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }

                is ProjectsUiState.Ready -> {
                    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                        val gridColumns = if (maxWidth >= 720.dp) 3 else 2

                        LazyVerticalGrid(
                            columns = GridCells.Fixed(gridColumns),
                            contentPadding = PaddingValues(
                                start = 16.dp,
                                end = 16.dp,
                                top = 16.dp,
                                bottom = 28.dp + navBottomPadding,
                            ),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier
                                .fillMaxSize()
                                .testTag("projects_grid"),
                        ) {
                            item(span = { GridItemSpan(gridColumns) }, key = "hero_new_project") {
                                NewProjectHeroCard(
                                    selectedRatio = selectedQuickRatio,
                                    onSelectRatio = { selectedQuickRatio = it },
                                    onCreateClick = { viewModel.showCreateDialog(selectedQuickRatio) },
                                )
                            }

                            if (state.projects.isEmpty()) {
                                item(span = { GridItemSpan(gridColumns) }, key = "empty_viewfinder") {
                                    MinimalistViewfinderEmptyState(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 48.dp, bottom = 32.dp),
                                    )
                                }
                            } else {
                                item(span = { GridItemSpan(gridColumns) }, key = "recent_header") {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(top = 8.dp, bottom = 2.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = stringResource(R.string.projects_recent_label),
                                            style = StudioTextStyles.SectionHeader,
                                            color = colors.textSecondary,
                                        )
                                        Text(
                                            text = "${state.projects.size}",
                                            style = StudioTextStyles.BadgeMetric,
                                            color = colors.textTertiary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(4.dp))
                                                .background(colors.charcoal)
                                                .border(0.5.dp, colors.hairline, RoundedCornerShape(4.dp))
                                                .padding(horizontal = 6.dp, vertical = 2.dp),
                                        )
                                    }
                                }

                                items(
                                    items = state.projects,
                                    key = { it.id },
                                ) { project ->
                                    ProjectThumbnailCard(
                                        project = project,
                                        onOpen = { onOpenProject(project.id) },
                                        onRename = { viewModel.showRenameDialog(project) },
                                        onDuplicate = { viewModel.duplicateProject(project, copySuffix) },
                                        onDelete = { viewModel.showDeleteConfirmation(project) },
                                    )
                                }
                            }
                        }
                    }

                    when (val dialog = state.dialogState) {
                        ProjectsDialogState.Hidden -> Unit
                        is ProjectsDialogState.Create -> {
                            CreateProjectDialog(
                                initialAspectRatio = dialog.initialAspectRatio,
                                onDismiss = viewModel::dismissDialog,
                                onCreate = { title, ratio, fps ->
                                    viewModel.createProject(
                                        title = title,
                                        aspectRatio = ratio,
                                        targetFps = fps,
                                        openImmediately = true,
                                    )
                                },
                            )
                        }

                        is ProjectsDialogState.Rename -> {
                            RenameProjectDialog(
                                project = dialog.project,
                                onDismiss = viewModel::dismissDialog,
                                onConfirm = { updatedTitle ->
                                    viewModel.renameProject(dialog.project.id, updatedTitle)
                                },
                            )
                        }

                        is ProjectsDialogState.ConfirmDelete -> {
                            DeleteProjectDialog(
                                project = dialog.project,
                                onDismiss = viewModel::dismissDialog,
                                onConfirmDelete = {
                                    viewModel.deleteProject(dialog.project.id)
                                },
                            )
                        }

                        ProjectsDialogState.Storage -> {
                            StorageInfoSheet(
                                projectCount = state.projects.size,
                                totalClipCount = state.projects.sumOf { it.clipCount },
                                onDismiss = viewModel::dismissDialog,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProjectsTopBar(
    onOpenStorage: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    Row(
        modifier = modifier
            .height(54.dp)
            .padding(start = 16.dp, end = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            FrameFlowLogoMark(modifier = Modifier.size(18.dp))
            Text(
                text = stringResource(R.string.app_name),
                style = StudioTextStyles.Wordmark,
                color = colors.textPrimary,
            )
        }

        IconButton(
            onClick = onOpenStorage,
            modifier = Modifier.testTag("projects_storage_button"),
        ) {
            Icon(
                imageVector = Icons.Outlined.Settings,
                contentDescription = stringResource(R.string.cd_settings_storage),
                tint = colors.textSecondary,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}

@Composable
private fun FrameFlowLogoMark(modifier: Modifier = Modifier) {
    val cyan = FrameFlowThemeTokens.colors.cyan
    val subtle = FrameFlowThemeTokens.colors.textPrimary.copy(alpha = 0.85f)
    Canvas(modifier = modifier) {
        val stroke = 1.8.dp.toPx()
        val inset = stroke * 0.6f
        val corner = size.minDimension * 0.34f
        // Top-left cyan bracket
        drawLine(cyan, Offset(inset, inset), Offset(inset + corner, inset), stroke, StrokeCap.Round)
        drawLine(cyan, Offset(inset, inset), Offset(inset, inset + corner), stroke, StrokeCap.Round)
        // Bottom-right cyan bracket
        drawLine(cyan, Offset(size.width - inset, size.height - inset), Offset(size.width - inset - corner, size.height - inset), stroke, StrokeCap.Round)
        drawLine(cyan, Offset(size.width - inset, size.height - inset), Offset(size.width - inset, size.height - inset - corner), stroke, StrokeCap.Round)
        // Minimal frame slash
        drawLine(
            color = subtle,
            start = Offset(size.width * 0.36f, size.height * 0.66f),
            end = Offset(size.width * 0.64f, size.height * 0.34f),
            strokeWidth = 1.5.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

@Composable
private fun NewProjectHeroCard(
    selectedRatio: AspectRatioPreset,
    onSelectRatio: (AspectRatioPreset) -> Unit,
    onCreateClick: () -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    val cardShape = RoundedCornerShape(14.dp)
    val interactionSource = remember { MutableInteractionSource() }

    val borderBrush = Brush.linearGradient(
        colors = listOf(
            colors.cyan.copy(alpha = 0.65f),
            colors.hairlineStrong,
            colors.cyan.copy(alpha = 0.20f),
        ),
    )
    val fillBrush = Brush.linearGradient(
        colors = listOf(
            colors.charcoalElevated,
            colors.obsidian,
        ),
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .background(fillBrush, cardShape)
            .border(width = 1.dp, brush = borderBrush, shape = cardShape),
    ) {
        // High-contrast tappable New Project trigger row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .studioPressScale(interactionSource, pressedScale = 0.985f)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(color = colors.cyan.copy(alpha = 0.18f)),
                    role = Role.Button,
                    onClick = onCreateClick,
                )
                .padding(horizontal = 16.dp, vertical = 16.dp)
                .testTag("create_project_fab"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(colors.cyan),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Add,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                }

                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = stringResource(R.string.action_new_project),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.textPrimary,
                    )
                    Text(
                        text = stringResource(R.string.projects_hero_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.textSecondary,
                    )
                }
            }

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = colors.cyan,
                modifier = Modifier.size(20.dp),
            )
        }

        StudioHairlineDivider(modifier = Modifier.fillMaxWidth())

        // Quick-select aspect ratio row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AspectRatioPreset.entries.forEach { preset ->
                val isSelected = preset == selectedRatio
                StudioSelectChip(
                    label = preset.ratioLabel,
                    selected = isSelected,
                    onClick = { onSelectRatio(preset) },
                    leadingContent = {
                        MiniRatioGlyph(
                            aspectFloat = preset.aspectFloat,
                            color = if (isSelected) colors.cyan else colors.textTertiary,
                        )
                    },
                    modifier = Modifier.testTag("hero_ratio_${preset.name}"),
                )
            }
        }
    }
}

@Composable
private fun MiniRatioGlyph(
    aspectFloat: Float,
    color: Color,
) {
    val w = if (aspectFloat >= 1f) 11.dp else (11f * aspectFloat).dp.coerceAtLeast(6.dp)
    val h = if (aspectFloat >= 1f) (11f / aspectFloat).dp.coerceAtLeast(6.dp) else 11.dp
    Box(
        modifier = Modifier
            .size(width = w, height = h)
            .border(width = 1.dp, color = color, shape = RoundedCornerShape(1.5.dp)),
    )
}

@Composable
private fun ProjectThumbnailCard(
    project: TimelineProject,
    onOpen: () -> Unit,
    onRename: () -> Unit,
    onDuplicate: () -> Unit,
    onDelete: () -> Unit,
) {
    val colors = FrameFlowThemeTokens.colors
    var menuExpanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val cardShape = RoundedCornerShape(10.dp)

    val durationText = formatCompactDuration(project.durationMs)
    val resText = project.aspectRatio.resolutionTag()
    val badgeText = "$durationText • $resText"

    val relativeTime = remember(project.updatedAtMs) {
        DateUtils.getRelativeTimeSpanString(
            project.updatedAtMs,
            System.currentTimeMillis(),
            DateUtils.MINUTE_IN_MILLIS,
            DateUtils.FORMAT_ABBREV_RELATIVE,
        ).toString()
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .studioPressScale(interactionSource, pressedScale = 0.965f)
            .clip(cardShape)
            .background(colors.charcoal, cardShape)
            .border(width = 0.75.dp, color = colors.hairline, shape = cardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = colors.cyan.copy(alpha = 0.16f)),
                role = Role.Button,
                onClick = onOpen,
            )
            .testTag("project_card_${project.id}"),
    ) {
        // 16:9 dark studio preview frame
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(16f / 9f)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            colors.trueBlack,
                            colors.obsidian,
                            colors.charcoalElevated.copy(alpha = 0.85f),
                        ),
                    ),
                ),
        ) {
            ProjectFramePreviewCanvas(
                aspectFloat = project.aspectRatio.aspectFloat,
                hasClips = project.clipCount > 0,
                hasMultipleTracks = project.trackCount > 1,
                modifier = Modifier.fillMaxSize(),
            )

            // Bottom-left glassmorphic badge: "01:24 • 1080p"
            StudioGlassBadge(
                text = badgeText,
                accentDotColor = if (project.clipCount > 0) colors.cyan else colors.textTertiary,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(7.dp),
            )
        }

        StudioHairlineDivider(modifier = Modifier.fillMaxWidth())

        // Compact metadata footer with subtle overflow menu
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = project.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = colors.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${project.aspectRatio.ratioLabel} · ${project.targetFps.fps}p · $relativeTime",
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("project_menu_${project.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.MoreVert,
                        contentDescription = stringResource(R.string.action_more_options),
                        tint = colors.textSecondary,
                        modifier = Modifier.size(18.dp),
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false },
                    containerColor = colors.obsidian,
                    border = androidx.compose.foundation.BorderStroke(0.75.dp, colors.hairlineStrong),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_open)) },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        colors = MenuDefaults.itemColors(
                            textColor = colors.textPrimary,
                            leadingIconColor = colors.cyan,
                        ),
                        onClick = {
                            menuExpanded = false
                            onOpen()
                        },
                        modifier = Modifier.testTag("menu_open_${project.id}"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_rename)) },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.Edit,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        colors = MenuDefaults.itemColors(
                            textColor = colors.textPrimary,
                            leadingIconColor = colors.textSecondary,
                        ),
                        onClick = {
                            menuExpanded = false
                            onRename()
                        },
                        modifier = Modifier.testTag("menu_rename_${project.id}"),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_duplicate)) },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        colors = MenuDefaults.itemColors(
                            textColor = colors.textPrimary,
                            leadingIconColor = colors.textSecondary,
                        ),
                        onClick = {
                            menuExpanded = false
                            onDuplicate()
                        },
                        modifier = Modifier.testTag("menu_duplicate_${project.id}"),
                    )
                    StudioHairlineDivider(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp),
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_delete)) },
                        leadingIcon = {
                            Icon(
                                Icons.Outlined.DeleteOutline,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                        },
                        colors = MenuDefaults.itemColors(
                            textColor = MaterialTheme.colorScheme.error,
                            leadingIconColor = MaterialTheme.colorScheme.error,
                        ),
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        },
                        modifier = Modifier.testTag("menu_delete_${project.id}"),
                    )
                }
            }
        }
    }
}

@Composable
private fun ProjectFramePreviewCanvas(
    aspectFloat: Float,
    hasClips: Boolean,
    hasMultipleTracks: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    Canvas(modifier = modifier) {
        val pad = 10.dp.toPx()
        val availW = (size.width - pad * 2f).coerceAtLeast(1f)
        val availH = (size.height - pad * 2f).coerceAtLeast(1f)

        val frameW: Float
        val frameH: Float
        if (aspectFloat > availW / availH) {
            frameW = availW * 0.72f
            frameH = frameW / aspectFloat
        } else {
            frameH = availH * 0.76f
            frameW = frameH * aspectFloat
        }
        val left = (size.width - frameW) / 2f
        val top = (size.height - frameH) / 2f - 4.dp.toPx()

        // Subtle inner canvas representing the sequence frame aspect ratio
        drawRoundRect(
            color = colors.charcoal.copy(alpha = 0.7f),
            topLeft = Offset(left, top),
            size = Size(frameW, frameH),
            cornerRadius = CornerRadius(3.dp.toPx()),
        )
        drawRoundRect(
            color = if (hasClips) colors.cyan.copy(alpha = 0.30f) else colors.hairlineStrong.copy(alpha = 0.65f),
            topLeft = Offset(left, top),
            size = Size(frameW, frameH),
            cornerRadius = CornerRadius(3.dp.toPx()),
            style = Stroke(width = 0.75.dp.toPx()),
        )

        // Minimal corner viewfinder ticks on outer 16:9 container
        val tick = 7.dp.toPx()
        val tickColor = colors.hairlineStrong
        val tickStroke = 1.dp.toPx()
        drawLine(tickColor, Offset(pad, pad), Offset(pad + tick, pad), tickStroke)
        drawLine(tickColor, Offset(pad, pad), Offset(pad, pad + tick), tickStroke)
        drawLine(tickColor, Offset(size.width - pad, pad), Offset(size.width - pad - tick, pad), tickStroke)
        drawLine(tickColor, Offset(size.width - pad, pad), Offset(size.width - pad, pad + tick), tickStroke)

        // Subtle multi-track studio indicator bars inside the frame if populated
        if (hasClips) {
            val barY = top + frameH - 7.dp.toPx()
            val barW = (frameW - 8.dp.toPx()).coerceAtLeast(8f)
            drawRoundRect(
                color = colors.videoAccent.copy(alpha = 0.55f),
                topLeft = Offset(left + 4.dp.toPx(), barY),
                size = Size(barW * 0.62f, 2.5.dp.toPx()),
                cornerRadius = CornerRadius(2.dp.toPx()),
            )
            if (hasMultipleTracks) {
                drawRoundRect(
                    color = colors.audioAccent.copy(alpha = 0.55f),
                    topLeft = Offset(left + 4.dp.toPx() + barW * 0.66f, barY),
                    size = Size(barW * 0.34f, 2.5.dp.toPx()),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                )
            }
        }
    }
}

@Composable
private fun MinimalistViewfinderEmptyState(
    modifier: Modifier = Modifier,
) {
    val colors = FrameFlowThemeTokens.colors
    Column(
        modifier = modifier
            .padding(horizontal = 24.dp)
            .testTag("empty_projects_state"),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier.size(64.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val stroke = 1.4.dp.toPx()
                val inset = 6.dp.toPx()
                val corner = 12.dp.toPx()
                val bracketColor = colors.hairlineStrong

                // Four viewfinder corner brackets
                drawLine(bracketColor, Offset(inset, inset), Offset(inset + corner, inset), stroke, StrokeCap.Round)
                drawLine(bracketColor, Offset(inset, inset), Offset(inset, inset + corner), stroke, StrokeCap.Round)

                drawLine(bracketColor, Offset(size.width - inset, inset), Offset(size.width - inset - corner, inset), stroke, StrokeCap.Round)
                drawLine(bracketColor, Offset(size.width - inset, inset), Offset(size.width - inset, inset + corner), stroke, StrokeCap.Round)

                drawLine(bracketColor, Offset(inset, size.height - inset), Offset(inset + corner, size.height - inset), stroke, StrokeCap.Round)
                drawLine(bracketColor, Offset(inset, size.height - inset), Offset(inset, size.height - inset - corner), stroke, StrokeCap.Round)

                drawLine(bracketColor, Offset(size.width - inset, size.height - inset), Offset(size.width - inset - corner, size.height - inset), stroke, StrokeCap.Round)
                drawLine(bracketColor, Offset(size.width - inset, size.height - inset), Offset(size.width - inset, size.height - inset - corner), stroke, StrokeCap.Round)

                // Subtle dashed safe-area frame
                drawRoundRect(
                    color = colors.hairline,
                    topLeft = Offset(inset + 8.dp.toPx(), inset + 12.dp.toPx()),
                    size = Size(size.width - (inset + 8.dp.toPx()) * 2f, size.height - (inset + 12.dp.toPx()) * 2f),
                    cornerRadius = CornerRadius(2.dp.toPx()),
                    style = Stroke(
                        width = 0.8.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)),
                    ),
                )

                // Minimal cyan focus dot
                drawCircle(
                    color = colors.cyan.copy(alpha = 0.7f),
                    radius = 2.5.dp.toPx(),
                    center = center,
                )
            }
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = stringResource(R.string.empty_viewfinder_title),
                style = MaterialTheme.typography.titleSmall,
                color = colors.textPrimary,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.empty_viewfinder_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = colors.textTertiary,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 260.dp),
            )
        }
    }
}
