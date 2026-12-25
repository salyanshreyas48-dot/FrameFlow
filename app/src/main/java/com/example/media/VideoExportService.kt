package com.example.media

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.TransformationRequest
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.example.FrameFlowApplication
import com.example.MainActivity
import com.example.R
import com.example.domain.model.AspectRatioPreset
import com.example.domain.model.FrameRatePreset
import com.example.domain.model.MediaAsset
import com.example.domain.model.TimelineState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File

@OptIn(UnstableApi::class)
class VideoExportService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val progressHolder = ProgressHolder()

    private var activeTransformer: Transformer? = null
    private var activeRequest: ExportRequest? = null
    private var activeTempFile: File? = null
    private var usedFallbackProfile: Boolean = false
    private var isCancelledByUser: Boolean = false

    private val coordinator: ExportCoordinator
        get() = (application as FrameFlowApplication).appContainer.exportCoordinator

    private val repository
        get() = (application as FrameFlowApplication).appContainer.timelineRepository

    private val progressPoller = object : Runnable {
        override fun run() {
            val transformer = activeTransformer ?: return
            val request = activeRequest ?: return
            val state = transformer.getProgress(progressHolder)
            if (state == Transformer.PROGRESS_STATE_AVAILABLE) {
                val pct = progressHolder.progress.coerceIn(0, 99)
                val fallbackNote = if (usedFallbackProfile) {
                    getString(R.string.export_fallback_note)
                } else {
                    null
                }
                val msg = if (usedFallbackProfile) {
                    "Encoding compatibility profile ($pct%)…"
                } else {
                    "Rendering ${request.resolution.badge} ${request.fps.fps}fps ($pct%)…"
                }
                coordinator.updateState(
                    ExportJobState.Running(
                        projectId = request.projectId,
                        projectTitle = request.projectTitle,
                        progressPercent = pct,
                        statusMessage = msg,
                        fallbackNote = fallbackNote,
                    ),
                )
                postProgressNotification(request.projectTitle, pct, msg)
            }
            mainHandler.postDelayed(this, PROGRESS_POLL_INTERVAL_MS)
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL_EXPORT -> {
                handleCancelExport()
                return START_NOT_STICKY
            }

            ACTION_START_EXPORT -> {
                val request = extractRequest(intent) ?: run {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundInternal(
                    buildNotification(
                        title = "Exporting ${request.projectTitle}",
                        body = "Preparing timeline…",
                        progress = 0,
                        indeterminate = true,
                        ongoing = true,
                    ),
                )
                launchExport(request)
                return START_NOT_STICKY
            }

            else -> {
                stopSelf()
                return START_NOT_STICKY
            }
        }
    }

    private fun startForegroundInternal(notification: Notification) {
        val fgsType = if (Build.VERSION.SDK_INT >= 35) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
    }

    private fun launchExport(request: ExportRequest) {
        stopActiveTransformerOnly()
        isCancelledByUser = false
        usedFallbackProfile = false
        activeRequest = request

        serviceScope.launch {
            val timeline = repository.observeTimelineState(request.projectId).first()
            val mediaBin = repository.observeMediaBin(request.projectId).first()

            if (timeline == null) {
                failExport(request.projectId, "Project timeline not found.")
                return@launch
            }

            startTransformerAttempt(
                request = request,
                timeline = timeline,
                mediaAssets = mediaBin,
                isCompatibilityRetry = false,
            )
        }
    }

    private fun startTransformerAttempt(
        request: ExportRequest,
        timeline: TimelineState,
        mediaAssets: List<MediaAsset>,
        isCompatibilityRetry: Boolean,
    ) {
        val effectiveRequest = if (isCompatibilityRetry) {
            usedFallbackProfile = true
            val safeFps = if (request.fps == FrameRatePreset.FPS_60) {
                FrameRatePreset.FPS_30
            } else {
                request.fps
            }
            request.copy(
                resolution = ExportResolutionPreset.RES_720P,
                fps = safeFps,
                quality = ExportQualityPreset.STANDARD,
            )
        } else {
            request
        }

        val built = TimelineCompositionBuilder.buildExportComposition(
            context = this,
            timeline = timeline,
            mediaAssets = mediaAssets,
            forceSingleVideoSequence = isCompatibilityRetry,
            exportResolution = effectiveRequest.resolution,
            exportFps = effectiveRequest.fps,
        )

        val composition = built.composition
        if (composition == null || !built.hasPlayableMedia) {
            failExport(request.projectId, "Add at least one local video, photo, or audio clip before exporting.")
            return
        }

        val cacheDir = File(cacheDir, "exports").apply { mkdirs() }
        activeTempFile?.delete()
        val outputFile = File(cacheDir, "export_${request.projectId}_${System.currentTimeMillis()}.mp4")
        activeTempFile = outputFile

        val encoderFactory = DefaultEncoderFactory.Builder(this)
            .setEnableFallback(true)
            .setEnableFormatFallback(true)
            .setRequestedVideoEncoderSettings(
                VideoEncoderSettings.Builder()
                    .setBitrate(effectiveRequest.targetBitrateBps)
                    .setiFrameIntervalSeconds(2f)
                    .build(),
            )
            .build()

        val transformerBuilder = Transformer.Builder(this)
            .setEncoderFactory(encoderFactory)
            .addListener(
                object : Transformer.Listener {
                    override fun onFallbackApplied(
                        composition: Composition,
                        originalTransformationRequest: TransformationRequest,
                        fallbackTransformationRequest: TransformationRequest,
                    ) {
                        usedFallbackProfile = true
                        coordinator.updateState(
                            ExportJobState.Running(
                                projectId = request.projectId,
                                projectTitle = request.projectTitle,
                                progressPercent = progressHolder.progress.coerceIn(0, 99),
                                statusMessage = "Switching to device-compatible codec…",
                                fallbackNote = getString(R.string.export_fallback_note),
                            ),
                        )
                    }

                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                        mainHandler.removeCallbacks(progressPoller)
                        if (isCancelledByUser) return
                        persistAndCompleteExport(effectiveRequest, outputFile)
                    }

                    override fun onError(
                        composition: Composition,
                        exportResult: ExportResult,
                        exportException: ExportException,
                    ) {
                        mainHandler.removeCallbacks(progressPoller)
                        if (isCancelledByUser) return

                        if (!isCompatibilityRetry) {
                            coordinator.updateState(
                                ExportJobState.Running(
                                    projectId = request.projectId,
                                    projectTitle = request.projectTitle,
                                    progressPercent = 0,
                                    statusMessage = "Retrying with GPU compatibility fallback…",
                                    fallbackNote = getString(R.string.export_fallback_note),
                                ),
                            )
                            postProgressNotification(
                                projectTitle = request.projectTitle,
                                progress = 0,
                                message = "Retrying with compatibility encoder…",
                            )
                            startTransformerAttempt(
                                request = request,
                                timeline = timeline,
                                mediaAssets = mediaAssets,
                                isCompatibilityRetry = true,
                            )
                        } else {
                            outputFile.delete()
                            val detail = exportException.localizedMessage
                                ?: exportException.errorCodeName
                            failExport(request.projectId, "Export failed: $detail")
                        }
                    }
                },
            )

        if (isCompatibilityRetry) {
            transformerBuilder.setVideoMimeType(MimeTypes.VIDEO_H264)
        } else {
            transformerBuilder.setVideoMimeType(effectiveRequest.codec.mimeType)
        }

        val transformer = transformerBuilder.build()
        activeTransformer = transformer

        coordinator.updateState(
            ExportJobState.Running(
                projectId = request.projectId,
                projectTitle = request.projectTitle,
                progressPercent = 0,
                statusMessage = if (isCompatibilityRetry) {
                    "Encoding 720p H.264 compatibility profile…"
                } else {
                    "Rendering ${effectiveRequest.resolution.badge} ${effectiveRequest.fps.fps}fps…"
                },
                fallbackNote = if (usedFallbackProfile) getString(R.string.export_fallback_note) else null,
            ),
        )

        transformer.start(composition, outputFile.absolutePath)
        mainHandler.removeCallbacks(progressPoller)
        mainHandler.postDelayed(progressPoller, PROGRESS_POLL_INTERVAL_MS)
    }

    private fun persistAndCompleteExport(
        effectiveRequest: ExportRequest,
        tempOutputFile: File,
    ) {
        serviceScope.launch {
            runCatching {
                MediaStoreVideoSaver.saveMp4ToGallery(
                    context = this@VideoExportService,
                    sourceFile = tempOutputFile,
                    projectTitle = effectiveRequest.projectTitle,
                )
            }.onSuccess { saved ->
                tempOutputFile.delete()
                val (widthPx, heightPx) = effectiveRequest.dimensions
                coordinator.updateState(
                    ExportJobState.Completed(
                        projectId = effectiveRequest.projectId,
                        projectTitle = effectiveRequest.projectTitle,
                        outputUri = saved.contentUri.toString(),
                        displayName = saved.displayName,
                        fileSizeBytes = saved.fileSizeBytes,
                        usedCodecFallback = usedFallbackProfile,
                        widthPx = widthPx,
                        heightPx = heightPx,
                        fps = effectiveRequest.fps.fps,
                    ),
                )
                postCompletionNotification(effectiveRequest.projectTitle, saved.displayName)
                stopForegroundAndSelf()
            }.onFailure { err ->
                tempOutputFile.delete()
                failExport(
                    effectiveRequest.projectId,
                    err.localizedMessage ?: "Failed to save video to Movies.",
                )
            }
        }
    }

    private fun handleCancelExport() {
        isCancelledByUser = true
        val projectId = activeRequest?.projectId ?: -1L
        stopActiveTransformerOnly()
        activeTempFile?.delete()
        activeTempFile = null
        coordinator.updateState(ExportJobState.Cancelled(projectId))
        stopForegroundAndSelf()
    }

    private fun failExport(projectId: Long, reason: String) {
        stopActiveTransformerOnly()
        activeTempFile?.delete()
        activeTempFile = null
        coordinator.updateState(ExportJobState.Failed(projectId, reason))
        stopForegroundAndSelf()
    }

    private fun stopActiveTransformerOnly() {
        mainHandler.removeCallbacks(progressPoller)
        runCatching { activeTransformer?.cancel() }
        activeTransformer = null
    }

    private fun stopForegroundAndSelf() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.export_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.export_notification_channel_desc)
            }
            manager.createNotificationChannel(channel)
        }
    }

    private fun postProgressNotification(
        projectTitle: String,
        progress: Int,
        message: String,
    ) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(
            NOTIFICATION_ID,
            buildNotification(
                title = "Exporting $projectTitle",
                body = message,
                progress = progress,
                indeterminate = false,
                ongoing = true,
            ),
        )
    }

    private fun postCompletionNotification(projectTitle: String, displayName: String) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.notify(
            COMPLETION_NOTIFICATION_ID,
            buildNotification(
                title = "Export saved: $projectTitle",
                body = "Saved to Movies/FrameFlow/$displayName",
                progress = 100,
                indeterminate = false,
                ongoing = false,
            ),
        )
    }

    private fun buildNotification(
        title: String,
        body: String,
        progress: Int,
        indeterminate: Boolean,
        ongoing: Boolean,
    ): Notification {
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openAppIntent)
            .setOnlyAlertOnce(true)
            .setOngoing(ongoing)

        if (ongoing) {
            val cancelIntent = PendingIntent.getService(
                this,
                1,
                createCancelIntent(this),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            builder.setProgress(100, progress, indeterminate)
            builder.addAction(0, getString(R.string.action_cancel), cancelIntent)
        }
        return builder.build()
    }

    private fun extractRequest(intent: Intent): ExportRequest? {
        val projectId = intent.getLongExtra(EXTRA_PROJECT_ID, -1L)
        if (projectId <= 0L) return null
        val title = intent.getStringExtra(EXTRA_PROJECT_TITLE).orEmpty().ifBlank { "FrameFlow Edit" }
        val aspectName = intent.getStringExtra(EXTRA_ASPECT_RATIO).orEmpty()
        val resName = intent.getStringExtra(EXTRA_RESOLUTION).orEmpty()
        val fpsValue = intent.getIntExtra(EXTRA_FPS, 30)
        val qualityName = intent.getStringExtra(EXTRA_QUALITY).orEmpty()
        val codecName = intent.getStringExtra(EXTRA_CODEC).orEmpty()

        return ExportRequest(
            projectId = projectId,
            projectTitle = title,
            aspectRatio = AspectRatioPreset.fromNameOrDefault(aspectName),
            resolution = ExportResolutionPreset.entries.firstOrNull { it.name == resName }
                ?: ExportResolutionPreset.RES_1080P,
            fps = FrameRatePreset.fromFpsOrDefault(fpsValue),
            quality = ExportQualityPreset.entries.firstOrNull { it.name == qualityName }
                ?: ExportQualityPreset.STANDARD,
            codec = ExportCodecPreset.entries.firstOrNull { it.name == codecName }
                ?: ExportCodecPreset.H264_AVC,
        )
    }

    override fun onDestroy() {
        stopActiveTransformerOnly()
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL_ID = "frameflow_export_channel"
        private const val NOTIFICATION_ID = 4102
        private const val COMPLETION_NOTIFICATION_ID = 4103
        private const val PROGRESS_POLL_INTERVAL_MS = 250L

        private const val ACTION_START_EXPORT = "com.example.action.START_EXPORT"
        private const val ACTION_CANCEL_EXPORT = "com.example.action.CANCEL_EXPORT"

        private const val EXTRA_PROJECT_ID = "extra_project_id"
        private const val EXTRA_PROJECT_TITLE = "extra_project_title"
        private const val EXTRA_ASPECT_RATIO = "extra_aspect_ratio"
        private const val EXTRA_RESOLUTION = "extra_resolution"
        private const val EXTRA_FPS = "extra_fps"
        private const val EXTRA_QUALITY = "extra_quality"
        private const val EXTRA_CODEC = "extra_codec"

        fun createStartIntent(context: Context, request: ExportRequest): Intent =
            Intent(context, VideoExportService::class.java).apply {
                action = ACTION_START_EXPORT
                putExtra(EXTRA_PROJECT_ID, request.projectId)
                putExtra(EXTRA_PROJECT_TITLE, request.projectTitle)
                putExtra(EXTRA_ASPECT_RATIO, request.aspectRatio.name)
                putExtra(EXTRA_RESOLUTION, request.resolution.name)
                putExtra(EXTRA_FPS, request.fps.fps)
                putExtra(EXTRA_QUALITY, request.quality.name)
                putExtra(EXTRA_CODEC, request.codec.name)
            }

        fun createCancelIntent(context: Context): Intent =
            Intent(context, VideoExportService::class.java).apply {
                action = ACTION_CANCEL_EXPORT
            }
    }
}
