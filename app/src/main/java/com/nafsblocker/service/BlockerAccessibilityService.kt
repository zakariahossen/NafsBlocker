package com.nafsblocker.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Browser
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.nafsblocker.data.*
import com.nafsblocker.permissions.PermissionsHelper
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class BlockerAccessibilityService : AccessibilityService() {
    private data class Rules(
        val apps: Set<String> = emptySet(),
        val sites: Set<String> = emptySet(),
        val keywords: KeywordMatcher = KeywordMatcher(emptyList()),
        val settings: Settings = Settings(),
        val uninstallRequest: TimeDelayRequest? = null
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var rules: StateFlow<Rules>
    private var ignored = emptySet<String>()
    private var lastBlock = 0L
    private var pending = false
    private var windowClass = ""
    private val packageReceiver = PackageAddedReceiver()

    override fun onServiceConnected() {
        getSystemService(android.app.NotificationManager::class.java).cancel(ProtectionWatchdogWorker.ALERT_ID)
        val dao = AppDatabase.get(this).blockedItems()
        fun values(t: BlockType) = dao.observe(t).map { list -> list.map { it.value.lowercase() }.toSet() }
        rules = combine(
            values(BlockType.APP), values(BlockType.WEBSITE), values(BlockType.KEYWORD),
            SettingsRepository(applicationContext).settings,
            AppDatabase.get(this).timeDelays().observeAll()
        ) { a, w, k, s, d ->
            Rules(a, w.map { hostOf(it) ?: it }.toSet(), KeywordMatcher(k), s, d.find { it.featureKey == Feature.UNINSTALL.key })
        }
            .stateIn(scope, SharingStarted.Eagerly, Rules())

        ContextCompat.registerReceiver(
            this, packageReceiver,
            IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        // Never block our app, system UI, launchers, the keyboard or the phone app.
        val keyboard = android.provider.Settings.Secure
            .getString(contentResolver, android.provider.Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')
        ignored = SupportedBrowsers.launchers(this) + listOfNotNull(
            packageName, "com.android.systemui", keyboard,
            getSystemService(TelecomManager::class.java).defaultDialerPackage
        )
    }

    // Coalesces bursts of events into one scan of the current window.
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && event.packageName?.toString() in GUARDED) {
            val name = event.className?.toString().orEmpty()
            if (!name.startsWith("android.widget.") && !name.startsWith("android.view.")) windowClass = name
        }
        if (pending || !::rules.isInitialized) return
        pending = true
        handler.postDelayed({ pending = false; scan() }, 150)
    }

    private fun scan() {
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (pkg in GUARDED && isLockedScreen(root)) {
            return kick(Hit("Protection Locked by 24h TimeDelay", "System settings", "Protection Setting"))
        }
        if (SystemClock.elapsedRealtime() - lastBlock < COOLDOWN_MS) return
        if (pkg in ignored) return
        val r = rules.value
        val on = r.settings.enabled
        val adult = Feature.ADULT_FILTER in on

        if (pkg.lowercase() in r.apps) return kick(Hit("Blocked App", label(pkg), SOURCE_CUSTOM))
        if (Feature.BROWSERS in on && SupportedBrowsers.isUnsupportedBrowser(this, pkg)) return kick(Hit("Unsupported Browser", label(pkg), "Protection Setting"))

        val barId = SupportedBrowsers.urlBarIds[pkg]
        if (barId != null) {
            val bar = root.findAccessibilityNodeInfosByViewId(barId).firstOrNull()
            // A focused bar means the person is still typing.
            val url = if (bar != null) {
                if (bar.isFocused) return
                bar.text?.toString()
            } else find(root) {
                it.className == "android.widget.EditText" && !it.isFocused && hostOf(it.text?.toString().orEmpty()) != null
            }?.text?.toString()
            if (url.isNullOrBlank()) return

            val host = hostOf(url)
            val decoded = Uri.decode(url)
            val hit = host?.let { h -> r.sites.firstOrNull { h == it || h.endsWith(".$it") } }
                ?.let { Hit("Blocked Website", it, SOURCE_CUSTOM) }
                ?: r.keywords.find(decoded)?.let { Hit("Blocked Keyword", it, SOURCE_CUSTOM) }
                ?: (if (adult) (host?.let { h -> AdultFilter.findFragment(h)?.let { "$h (contains $it)" } }
                    ?: AdultFilter.findKeyword(decoded))?.let { Hit("Adult Filter", it, SOURCE_BUILT_IN) } else null)
                ?: return
            redirect(pkg)
            block(hit)
        } else if (pkg !in GUARDED) {
            // Settings is skipped so a keyword can't lock the person out of it.
            var hit: Hit? = null
            find(root) { node ->
                val t = if (node.isEditable) null else node.text ?: node.contentDescription
                if (t != null) hit = r.keywords.find(t)?.let { Hit("Blocked Keyword", it, SOURCE_CUSTOM) }
                    ?: (if (adult) AdultFilter.findKeyword(t)?.let { Hit("Adult Filter", it, SOURCE_BUILT_IN) } else null)
                hit != null
            }
            hit?.let { kick(it) }
        }
    }

    private fun label(pkg: String) = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    }.getOrDefault(pkg)

    /** Uses window class names and our own name, so it does not depend on the phone's language. */
    private fun isLockedScreen(root: AccessibilityNodeInfo): Boolean {
        val r = rules.value
        if (Feature.UNINSTALL !in r.settings.enabled || TimeDelayManager.isUnlocked(r.uninstallRequest)) return false
        if (SystemClock.elapsedRealtime() < PermissionsHelper.allowSettingsUntilMs) return false
        fun matches(vararg names: String) = names.any { windowClass.contains(it, ignoreCase = true) }
        if (matches("DeviceAdminAdd", "DeviceAdminSettings")) return true
        val sensitive = root.packageName.toString() != "com.android.settings" || matches(
            "InstalledAppDetails", "AppInfoDashboard", "ApplicationsDetails", "SubSettings",
            "AccessibilitySettings", "ToggleAccessibilityServicePreference"
        )
        return sensitive && listOf("Nafs Blocker", packageName).any {
            root.findAccessibilityNodeInfosByText(it).isNotEmpty()
        }
    }

    /** Breadth-first search over visible nodes, capped to stay responsive. */
    private fun find(root: AccessibilityNodeInfo, test: (AccessibilityNodeInfo) -> Boolean): AccessibilityNodeInfo? {
        val queue = ArrayDeque<Pair<AccessibilityNodeInfo, Int>>()
        queue.add(root to 0)
        var seen = 0
        while (queue.isNotEmpty() && seen++ < MAX_NODES) {
            val (node, depth) = queue.removeFirst()
            if (node.isVisibleToUser && test(node)) return node
            if (depth < MAX_DEPTH) for (i in 0 until node.childCount) node.getChild(i)?.let { queue.add(it to depth + 1) }
        }
        return null
    }

    private fun redirect(pkg: String) {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com"))
            .setPackage(pkg)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(Browser.EXTRA_APPLICATION_ID, packageName)
        runCatching { startActivity(intent) }.onFailure { performGlobalAction(GLOBAL_ACTION_HOME) }
    }

    private fun kick(hit: Hit) {
        performGlobalAction(GLOBAL_ACTION_HOME)
        block(hit)
    }

    private fun block(hit: Hit) {
        lastBlock = SystemClock.elapsedRealtime()
        scope.launch(Dispatchers.IO) {
            val log = AppDatabase.get(applicationContext).blockLog()
            log.insert(BlockLogEntity(type = hit.type, matchedValue = hit.value, source = hit.source))
            log.trim()
        }
        runCatching {
            startService(Intent(this, BlockOverlayService::class.java)
                .putExtra(BlockOverlayService.EXTRA_BLOCK_TYPE, hit.type)
                .putExtra(BlockOverlayService.EXTRA_MATCHED_VALUE, "${hit.value}\nSource: ${hit.source}"))
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        runCatching { unregisterReceiver(packageReceiver) }
        super.onDestroy()
    }

    private companion object {
        const val COOLDOWN_MS = 1200L
        const val MAX_NODES = 300
        const val MAX_DEPTH = 25
        val GUARDED = setOf(
            "com.android.settings", "com.samsung.accessibility", "com.miui.securitycenter",
            "com.samsung.android.lool", "com.coloros.safecenter", "com.vivo.permissionmanager"
        )
    }
}
