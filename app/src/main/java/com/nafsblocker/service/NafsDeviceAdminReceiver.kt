package com.nafsblocker.service

import android.app.admin.DeviceAdminReceiver
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nafsblocker.data.*
import kotlinx.coroutines.*

/** Keeps the process alive while a receiver finishes its disk work. */
internal fun BroadcastReceiver.async(block: suspend () -> Unit) {
    val result: BroadcastReceiver.PendingResult? = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try { block() } finally { result?.finish() }
    }
}

class NafsDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onDisableRequested(context: Context, intent: Intent): CharSequence =
        "Disabling Device Admin will allow Nafs Blocker to be uninstalled. Make sure your 24-hour TimeDelay has completed."

    override fun onEnabled(context: Context, intent: Intent) = update(context, true)
    override fun onDisabled(context: Context, intent: Intent) = update(context, false)

    private fun update(context: Context, on: Boolean) {
        val app = context.applicationContext
        async {
            SettingsRepository(app).set(Feature.UNINSTALL, on)
            TimeDelayManager(app).cancelRequest(Feature.UNINSTALL.key)
        }
    }
}
