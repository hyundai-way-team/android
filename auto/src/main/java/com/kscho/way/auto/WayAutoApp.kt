package com.kscho.way.auto

import android.app.Application

class WayAutoApp : Application() {
  lateinit var graph: AutoGraph
    private set

  override fun onCreate() {
    super.onCreate()
    graph = AutoGraph(this, AutoConfig(BuildConfig.SERVER_URL, BuildConfig.DEMO, BuildConfig.TMAP_APP_KEY, BuildConfig.TMAP_BASE_URL))
    graph.start()
  }
}
