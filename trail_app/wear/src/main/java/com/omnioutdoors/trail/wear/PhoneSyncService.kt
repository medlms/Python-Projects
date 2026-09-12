package com.omnioutdoors.trail.wear

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService

/**
 * Receives the live walk from the phone.
 *
 * Deliberately a push from the phone rather than a query from the watch: the
 * phone already has the fix, and waking the watch's radio to ask for data it is
 * about to be sent is how a watch app halves the battery life of both devices.
 */
class PhoneSyncService : WearableListenerService() {

    override fun onDataChanged(events: DataEventBuffer) {
        for (event in events) {
            if (event.type != DataEvent.TYPE_CHANGED) continue
            if (event.dataItem.uri.path != PATH) continue

            val map = DataMapItem.fromDataItem(event.dataItem).dataMap
            state = WearState(
                distanceLabel = map.getString(KEY_DISTANCE, "0 m"),
                climbLabel = map.getString(KEY_CLIMB, "↑0 m"),
                timeLabel = map.getString(KEY_TIME, "0m"),
                offRoute = map.getBoolean(KEY_OFF_ROUTE, false),
            )
        }
    }

    companion object {
        const val PATH = "/trail/live"
        const val KEY_DISTANCE = "distance"
        const val KEY_CLIMB = "climb"
        const val KEY_TIME = "time"
        const val KEY_OFF_ROUTE = "offRoute"

        /**
         * Last known state, held statically so the face renders immediately on
         * launch instead of showing zeros until the next push arrives.
         */
        @Volatile
        var state: WearState = WearState()
            internal set
    }
}
