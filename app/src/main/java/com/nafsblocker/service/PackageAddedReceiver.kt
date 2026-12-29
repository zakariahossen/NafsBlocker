package com.nafsblocker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.nafsblocker.data.*
import kotlinx.coroutines.flow.first

class PackageAddedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_PACKAGE_ADDED) return
        if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
        val pkg = intent.data?.schemeSpecificPart ?: return
        if (pkg == context.packageName) return
        val app = context.applicationContext
        async {
            if (Feature.NEW_APPS in SettingsRepository(app).settings.first().enabled) {
                AppDatabase.get(app).blockedItems()
                    .insert(BlockedItem(type = BlockType.APP, value = pkg.lowercase()))
            }
        }
    }
}
