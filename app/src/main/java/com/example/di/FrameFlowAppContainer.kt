package com.example.di

import android.content.Context
import com.example.data.local.FrameFlowDatabase
import com.example.data.local.snapshot.TimelineSnapshotCodec
import com.example.data.repository.OfflineTimelineRepository
import com.example.data.repository.TimelineRepository
import com.example.media.AndroidMediaProbe
import com.example.media.ExportCoordinator
import com.example.media.MediaProbe

class FrameFlowAppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: FrameFlowDatabase by lazy {
        FrameFlowDatabase.build(appContext)
    }

    val snapshotCodec: TimelineSnapshotCodec by lazy {
        TimelineSnapshotCodec()
    }

    val mediaProbe: MediaProbe by lazy {
        AndroidMediaProbe(appContext)
    }

    val exportCoordinator: ExportCoordinator by lazy {
        ExportCoordinator(appContext)
    }

    val timelineRepository: TimelineRepository by lazy {
        OfflineTimelineRepository(
            database = database,
            snapshotCodec = snapshotCodec,
            mediaProbe = mediaProbe,
        )
    }
}
