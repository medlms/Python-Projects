package com.omnioutdoors.trail

import android.app.Application
import com.omnioutdoors.trail.safety.DeadManSwitchWorker
import org.maplibre.android.MapLibre

class TrailApplication : Application() {

    val graph: TrailGraph by lazy { TrailGraph(this) }

    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)

        // Re-armed on every cold start as well as on boot. The worker is
        // unique and checks for an active lifeline before doing anything, so
        // this is cheap — and a watch that quietly stopped is the one failure
        // this feature cannot have.
        DeadManSwitchWorker.ensureScheduled(this)
    }
}
