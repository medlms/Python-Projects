package com.omnioutdoors.trail.safety

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * A reboot must not cancel the watch.
 *
 * Phones restart in pockets, and a battery that ran flat and was topped up
 * from a power bank is a normal event on a multi-day walk. Without this the
 * lifeline someone is relying on would end silently at the worst moment, and
 * nobody — walker or contact — would know it had.
 */
class BootRecoveryReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        // Re-arming is cheap and idempotent, and the worker itself checks
        // whether there is an active lifeline before doing anything.
        DeadManSwitchWorker.ensureScheduled(context.applicationContext)
    }
}
