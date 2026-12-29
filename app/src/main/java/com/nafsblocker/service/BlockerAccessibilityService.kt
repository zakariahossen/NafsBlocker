package com.nafsblocker.service

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Browser
import android.telecom.TelecomManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import com.nafsblocker.data.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class BlockerAccessibilityService : AccessibilityService() {
    private data class Rules(
        val apps: Set<String> = emptySet(),
        val sites: Set<String> = emptySet(),
        val keywords: Matcher = Matcher(emptyList()),
        val settings: Settings = Settings()
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var rules: StateFlow<Rules>
    private var ignored = emptySet<String>()
    private var lastBlock = 0L
    private var pending = false

    override fun onServiceConnected() {
        val dao = AppDatabase.get(this).blockedItems()
        fun values(t: BlockType) = dao.observe(t).map { list -> list.map { it.value.lowercase() }.toSet() }
        rules = combine(
            values(BlockType.APP), values(BlockType.WEBSITE), values(BlockType.KEYWORD),
            SettingsRepository(applicationContext).settings
        ) { a, w, k, s -> Rules(a, w.map { hostOf(it) ?: it }.toSet(), Matcher(k), s) }
            .stateIn(scope, SharingStarted.Eagerly, Rules())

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
        if (pending || !::rules.isInitialized) return
        pending = true
        handler.postDelayed({ pending = false; scan() }, 150)
    }

    private fun scan() {
        if (SystemClock.elapsedRealtime() - lastBlock < COOLDOWN_MS) return
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (pkg in ignored) return
        val r = rules.value
        val on = r.settings.enabled
        val adult = Feature.ADULT_FILTER in on

        if (pkg.lowercase() in r.apps) return kick("Blocked app")
        if (Feature.BROWSERS in on && SupportedBrowsers.isUnsupportedBrowser(this, pkg)) return kick("Unsupported browser")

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
            val reason = when {
                host != null && r.sites.any { host == it || host.endsWith(".$it") } -> "Blocked website"
                r.keywords.matches(decoded) -> "Blocked keyword"
                adult && (host != null && AdultFilter.matchesHost(host) || AdultFilter.matchesText(decoded)) -> "Adult content"
                else -> return
            }
            redirect(pkg)
            block(reason)
        } else if (pkg != "com.android.settings") {
            // Settings is skipped so a keyword can't lock the person out of it.
            val hit = find(root) {
                val t = if (it.isEditable) null else it.text ?: it.contentDescription
                t != null && (r.keywords.matches(t) || adult && AdultFilter.matchesText(t))
            }
            if (hit != null) kick("Blocked keyword")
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

    private fun kick(reason: String) {
        performGlobalAction(GLOBAL_ACTION_HOME)
        block(reason)
    }

    private fun block(reason: String) {
        lastBlock = SystemClock.elapsedRealtime()
        runCatching {
            startService(Intent(this, BlockOverlayService::class.java).putExtra(BlockOverlayService.EXTRA_REASON, reason))
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        super.onDestroy()
    }

    private companion object {
        const val COOLDOWN_MS = 1200L
        const val MAX_NODES = 300
        const val MAX_DEPTH = 25
    }
}
