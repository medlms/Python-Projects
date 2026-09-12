package com.omnioutdoors.trail.record

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.omnioutdoors.trail.MainActivity
import com.omnioutdoors.trail.R
import com.omnioutdoors.trail.TrailApplication
import com.omnioutdoors.trail.geo.PolylineCodec
import com.omnioutdoors.trail.ui.common.Units
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

/**
 * Recording that survives the screen going off and the app being swiped away.
 *
 * On a six-hour walk this is the whole point: Android will not let an app keep
 * the GPS open from the background without a foreground service, and every app
 * in this category that "stops recording when I lock the phone" has got this
 * wrong. The notification is not a formality — it is the live readout people
 * glance at without unlocking.
 */
class TrackingService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + kotlinx.coroutines.Dispatchers.Default)
    private var fixJob: Job? = null

    private lateinit var recorder: TrackRecorder
    private lateinit var engine: LocationEngine
    private var profile: BatteryProfile = BatteryProfile.DEFAULT

    override fun onCreate() {
        super.onCreate()
        val graph = (application as TrailApplication).graph
        recorder = graph.trackRecorder
        engine = LocationEngine(this)
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> start(intent)
            ACTION_PAUSE -> scope.launch { recorder.pause(); pushNotification() }
            ACTION_RESUME -> scope.launch { recorder.resume(); pushNotification() }
            ACTION_STOP -> stop()
            else -> start(intent)
        }
        // START_REDELIVER_INTENT so a service killed under memory pressure comes
        // back with the same extras and rejoins the walk rather than dropping it.
        return START_REDELIVER_INTENT
    }

    private fun start(intent: Intent?) {
        profile = intent?.getStringExtra(EXTRA_PROFILE)
            ?.let { runCatching { BatteryProfile.valueOf(it) }.getOrNull() }
            ?: BatteryProfile.DEFAULT

        val routePath = intent?.getStringExtra(EXTRA_ROUTE_POLYLINE)
            ?.let { PolylineCodec.decode(it) }
            ?: emptyList()

        startForegroundCompat(buildNotification("Starting…", "Waiting for a GPS fix"))

        fixJob?.cancel()
        fixJob = scope.launch {
            recorder.startOrResume(
                profile = profile,
                trailId = intent?.getStringExtra(EXTRA_TRAIL_ID),
                routeId = intent?.getLongExtra(EXTRA_ROUTE_ID, 0L)?.takeIf { it > 0 },
                routePath = routePath,
            )
            launch {
                // The notification follows recorder state rather than the fix
                // stream, so pausing updates it immediately instead of at the
                // next fix — which on Expedition is a minute away.
                recorder.state.collectLatest { pushNotification() }
            }
            engine.fixes(profile).collect { fix ->
                val outcome = recorder.onFix(fix)
                if (outcome.newlyOffRoute) raiseOffRouteAlert(outcome)
            }
        }
    }

    private fun stop() {
        fixJob?.cancel()
        scope.launch {
            recorder.stop()
            ServiceCompat.stopForeground(this@TrackingService, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun startForegroundCompat(notification: Notification) {
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            notification,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            } else {
                0
            },
        )
    }

    private fun pushNotification() {
        val state = recorder.state.value
        val summary = state.summary
        val title = when {
            state.paused -> "Paused"
            state.offRoute -> "Off route"
            else -> Units.distance(summary.lengthM)
        }
        val body = buildString {
            append(Units.duration(summary.movingS.toLong()))
            append(" · ")
            append(Units.distance(summary.lengthM))
            append(" · ↑")
            append(Units.distance(summary.gainM, forceMetres = true))
            state.remainingM?.let { append(" · ${Units.distance(it)} to go") }
        }
        notificationManager().notify(NOTIFICATION_ID, buildNotification(title, body))
    }

    private fun buildNotification(title: String, body: String): Notification {
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val paused = recorder.state.value.paused

        return NotificationCompat.Builder(this, CHANNEL_RECORDING)
            .setSmallIcon(R.drawable.ic_recording)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(open)
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            // Pause and Stop only. There is deliberately no Discard action
            // here: a destructive control one mis-tap from a glanceable
            // notification is how people lose a day's walk.
            .addAction(
                R.drawable.ic_recording,
                if (paused) "Resume" else "Pause",
                action(if (paused) ACTION_RESUME else ACTION_PAUSE),
            )
            .addAction(R.drawable.ic_recording, "Finish", action(ACTION_STOP))
            .build()
    }

    private fun action(name: String): PendingIntent = PendingIntent.getService(
        this,
        name.hashCode(),
        Intent(this, TrackingService::class.java).setAction(name),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /**
     * The wrong-turn alert.
     *
     * Sound *and* vibration, on its own high-importance channel, because the
     * phone is in a pocket under a waterproof and a silent banner is no alert
     * at all. [Routing.OffRouteDetector] has already debounced this across
     * several fixes, so reaching here means a real departure from the line.
     */
    private fun raiseOffRouteAlert(outcome: FixOutcome) {
        val distance = outcome.distanceOffM?.let { Units.distance(it, forceMetres = true) } ?: ""
        val bearing = outcome.bearingToRoute?.let { Units.compass(it) } ?: ""

        val notification = NotificationCompat.Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_off_route)
            .setContentTitle("Off route")
            .setContentText("You are $distance from the trail. It is $bearing of you.")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setAutoCancel(true)
            .build()
        notificationManager().notify(ALERT_NOTIFICATION_ID, notification)
        vibrate()
    }

    private fun vibrate() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as VibratorManager).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        }
        // Three long pulses: distinguishable from a message through a jacket.
        vibrator.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 400, 200, 400, 200, 400), -1))
    }

    private fun createChannels() {
        val manager = notificationManager()
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_RECORDING,
                "Recording",
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = "The live readout while a walk is being recorded."
                setShowBadge(false)
            }
        )
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ALERTS,
                "Navigation alerts",
                NotificationManager.IMPORTANCE_HIGH,
            ).apply {
                description = "Wrong-turn alerts. These need to reach you through a pocket."
                enableVibration(true)
                setSound(
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ALARM)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build(),
                )
            }
        )
    }

    private fun notificationManager(): NotificationManager =
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        fixJob?.cancel()
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.omnioutdoors.trail.START"
        const val ACTION_PAUSE = "com.omnioutdoors.trail.PAUSE"
        const val ACTION_RESUME = "com.omnioutdoors.trail.RESUME"
        const val ACTION_STOP = "com.omnioutdoors.trail.STOP"

        const val EXTRA_PROFILE = "profile"
        const val EXTRA_TRAIL_ID = "trailId"
        const val EXTRA_ROUTE_ID = "routeId"
        const val EXTRA_ROUTE_POLYLINE = "routePolyline"

        private const val CHANNEL_RECORDING = "recording"
        private const val CHANNEL_ALERTS = "nav_alerts"
        private const val NOTIFICATION_ID = 1001
        private const val ALERT_NOTIFICATION_ID = 1002

        fun start(
            context: Context,
            profile: BatteryProfile,
            trailId: String? = null,
            routeId: Long? = null,
            routePolyline: String? = null,
        ) {
            val intent = Intent(context, TrackingService::class.java)
                .setAction(ACTION_START)
                .putExtra(EXTRA_PROFILE, profile.name)
                .putExtra(EXTRA_TRAIL_ID, trailId)
                .putExtra(EXTRA_ROUTE_POLYLINE, routePolyline)
            routeId?.let { intent.putExtra(EXTRA_ROUTE_ID, it) }
            context.startForegroundService(intent)
        }

        fun send(context: Context, action: String) {
            context.startService(Intent(context, TrackingService::class.java).setAction(action))
        }
    }
}
