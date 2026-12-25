package com.example

import android.app.Application
import com.example.di.FrameFlowAppContainer

class FrameFlowApplication : Application() {
    val appContainer: FrameFlowAppContainer by lazy {
        FrameFlowAppContainer(this)
    }
}
