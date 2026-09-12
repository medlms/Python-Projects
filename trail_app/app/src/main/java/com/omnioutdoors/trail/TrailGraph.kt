package com.omnioutdoors.trail

import android.content.Context
import com.omnioutdoors.trail.data.db.TrailDatabase
import com.omnioutdoors.trail.data.repo.ConditionsRepository
import com.omnioutdoors.trail.data.repo.TrailRepository
import com.omnioutdoors.trail.offline.OfflineMapManager
import com.omnioutdoors.trail.offline.TileDownloader
import com.omnioutdoors.trail.record.TrackRecorder
import com.omnioutdoors.trail.safety.AlertDispatcher
import com.omnioutdoors.trail.safety.LifelineManager
import com.omnioutdoors.trail.weather.WeatherCache
import com.omnioutdoors.trail.weather.WeatherClient

/**
 * Hand-rolled dependency container.
 *
 * Deliberately not Hilt. This module is meant to be dropped into the
 * omni_outdoors monorepo beside sibling sub-apps that have their own DI
 * arrangements, and a second annotation processor with its own opinions about
 * the application class is the kind of thing that turns a two-hour merge into
 * a two-day one. Everything here is lazy, so nothing is built that a given
 * screen never touches.
 *
 * [trackRecorder] is a singleton on purpose: the recording service and the UI
 * observing it must be looking at the same walk, and two recorders writing the
 * same track is a corrupted day.
 */
class TrailGraph(private val context: Context) {

    val database: TrailDatabase by lazy { TrailDatabase.get(context) }

    val trailRepository: TrailRepository by lazy {
        TrailRepository(database.trails(), database.routes())
    }

    val conditionsRepository: ConditionsRepository by lazy {
        ConditionsRepository(database.conditions())
    }

    val trackRecorder: TrackRecorder by lazy {
        TrackRecorder(database.tracks(), database.trackPoints())
    }

    val tileDownloader: TileDownloader by lazy {
        TileDownloader(context, database.offlineRegions())
    }

    val offlineMapManager: OfflineMapManager by lazy {
        OfflineMapManager(database.offlineRegions(), tileDownloader)
    }

    val alertDispatcher: AlertDispatcher by lazy { AlertDispatcher(context) }

    val lifelineManager: LifelineManager by lazy {
        LifelineManager(database.safety(), alertDispatcher)
    }

    val weather: WeatherClient by lazy { WeatherClient(WeatherCache(context)) }
}
