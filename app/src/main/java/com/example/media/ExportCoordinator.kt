package com.example.media

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class ExportCoordinator(
    private val context: Context,
) {
    private val appContext = context.applicationContext

    private val _exportState = MutableStateFlow<ExportJobState>(ExportJobState.Idle)
    val exportState: StateFlow<ExportJobState> = _exportState.asStateFlow()

    private val _capabilities = MutableStateFlow(DeviceExportCapabilities.probe())
    val capabilities: StateFlow<DeviceExportCapabilities> = _capabilities.asStateFlow()

    fun refreshCapabilities() {
        _capabilities.value = DeviceExportCapabilities.probe()
    }

    fun startExport(request: ExportRequest) {
        _exportState.value = ExportJobState.Running(
            projectId = request.projectId,
            projectTitle = request.projectTitle,
            progressPercent = 0,
            statusMessage = "Preparing Media3 composition…",
        )
        val intent = VideoExportService.createStartIntent(appContext, request)
        ContextCompat.startForegroundService(appContext, intent)
    }

    fun cancelExport() {
        val intent = VideoExportService.createCancelIntent(appContext)
        appContext.startService(intent)
    }

    fun dismissState() {
        val current = _exportState.value
        if (current !is ExportJobState.Running) {
            _exportState.value = ExportJobState.Idle
        }
    }

    internal fun updateState(newState: ExportJobState) {
        _exportState.value = newState
    }
}
