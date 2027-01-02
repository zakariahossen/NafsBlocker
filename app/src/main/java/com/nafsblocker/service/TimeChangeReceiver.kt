package com.nafsblocker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nafsblocker.data.ClockIntegrityManager

class TimeChangeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in ACTIONS) return
        val app = context.applicationContext
        async { ClockIntegrityManager.check(app) }
    }

    companion object {
        val ACTIONS = listOf(Intent.ACTION_TIME_CHANGED, Intent.ACTION_DATE_CHANGED, Intent.ACTION_TIMEZONE_CHANGED)
    }
}
