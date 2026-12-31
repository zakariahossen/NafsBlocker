package com.nafsblocker.service

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings

object SupportedBrowsers {
    val urlBarIds = mapOf(
        "com.android.chrome" to "com.android.chrome:id/url_bar",
        "com.brave.browser" to "com.brave.browser:id/url_bar",
        "com.microsoft.emmx" to "com.microsoft.emmx:id/url_bar",
        "com.sec.android.app.sbrowser" to "com.sec.android.app.sbrowser:id/location_bar_edit_text",
        "org.mozilla.firefox" to "org.mozilla.firefox:id/mozac_browser_toolbar_url_view"
    )

    fun launchers(c: Context): Set<String> = c.packageManager.queryIntentActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), PackageManager.MATCH_DEFAULT_ONLY
    ).map { it.activityInfo.packageName }.toSet()

    fun isUnsupportedBrowser(c: Context, pkg: String): Boolean {
        if (pkg in urlBarIds || pkg == c.packageName || pkg in launchers(c)) return false
        val pm = c.packageManager
        if (pkg == Intent(Settings.ACTION_SETTINGS).resolveActivity(pm)?.packageName) return false
        val view = Intent(Intent.ACTION_VIEW, Uri.parse("https://example.com"))
            .addCategory(Intent.CATEGORY_BROWSABLE).setPackage(pkg)
        return pm.queryIntentActivities(view, PackageManager.MATCH_ALL).isNotEmpty()
    }
}
