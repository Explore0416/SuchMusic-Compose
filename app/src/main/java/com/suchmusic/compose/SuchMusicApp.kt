package com.suchmusic.compose

import android.app.Application

class SuchMusicApp : Application() {

    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        graph = AppGraph(this)
    }
}
