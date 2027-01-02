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
import com.nafsblocker.permissions.PrivateDns
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

class BlockerAccessibilityService : AccessibilityService() {
    private data class Rules(
        val apps: Set<String> = emptySet(),
        val sites: Set<String> = emptySet(),
        val keywords: KeywordMatcher = KeywordMatcher(emptyList()),
        val settings: Settings = Settings(),
        val uninstallRequest: TimeDelayRequest? = null,
        val dnsRequest: TimeDelayRequest? = null,
        val limits: Map<String, Int> = emptyMap(),
        val schedules: List<FocusModeSchedule> = emptyList()
    )

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var rules: StateFlow<Rules>
    private var ignored = emptySet<String>()
    private var lastBlock = 0L
    private var pending = false
    private var windowClass = ""
    private val lastUsageCheck = HashMap<String, Long>()
    private val overLimit = HashMap<String, String>()
    // Catches a limit running out while the screen is quiet.
    private val tick = object : Runnable {
        override fun run() { checkClock(); if (::rules.isInitialized) scan(); handler.postDelayed(this, 30_000) }
    }
    private val packageReceiver = PackageAddedReceiver()
    private val timeReceiver = TimeChangeReceiver()

    private fun checkClock() { scope.launch { ClockIntegrityManager.check(applicationContext) } }

    override fun onServiceConnected() {
        getSystemService(android.app.NotificationManager::class.java).cancel(ProtectionWatchdogWorker.ALERT_ID)
        val dao = AppDatabase.get(this).blockedItems()
        fun values(t: BlockType) = dao.observe(t).map { list -> list.map { it.value.lowercase() }.toSet() }
        rules = combine(
            values(BlockType.APP), values(BlockType.WEBSITE), values(BlockType.KEYWORD),
            SettingsRepository(applicationContext).settings,
            AppDatabase.get(this).timeDelays().observeAll()
        ) { a, w, k, s, d ->
            Rules(a, w.map { hostOf(it) ?: it }.toSet(), KeywordMatcher(k), s, d.find { it.featureKey == Feature.UNINSTALL.key },
                d.find { it.featureKey == Feature.DNS.key })
        }
            .combine(AppDatabase.get(this).timeLimits().getAll()) { r, l ->
                r.copy(limits = l.filter { it.enabled }.associate { it.packageName to it.dailyLimitMinutes })
            }
            .combine(AppDatabase.get(this).focusModes().getAll()) { r, f -> r.copy(schedules = f) }
            .stateIn(scope, SharingStarted.Eagerly, Rules())

        ContextCompat.registerReceiver(
            this, packageReceiver,
            IntentFilter(Intent.ACTION_PACKAGE_ADDED).apply { addDataScheme("package") },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )

        ContextCompat.registerReceiver(
            this, timeReceiver,
            IntentFilter().apply { TimeChangeReceiver.ACTIONS.forEach(::addAction) },
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        checkClock()
        handler.postDelayed(tick, 30_000)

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
        if (event != null && ::rules.isInitialized && guardPowerSaver(event)) return
        if (pending || !::rules.isInitialized) return
        pending = true
        handler.postDelayed({ pending = false; scan() }, 150)
    }

    private fun scan() {
        val root = rootInActiveWindow ?: return
        val pkg = root.packageName?.toString() ?: return
        if (pkg in GUARDED && isLockedScreen(root)) {
            return kick(Hit("Protection Locked by TimeDelay", "System settings", "Protection Setting"))
        }
        if (pkg in GUARDED && isDnsLocked(root)) {
            return kick(Hit("DNS Protection Active", "Changing Private DNS is locked by TimeDelay", "Protection Setting"))
        }
        if (SystemClock.elapsedRealtime() - lastBlock < COOLDOWN_MS) return
        if (pkg in GUARDED && isClockScreen(root)) {
            windowClass = ""
            return kick(Hit("Clock Changes Locked", "Preventing TimeDelay bypass", SOURCE_PROTECTION))
        }
        if (pkg in ignored) return
        val r = rules.value
        val on = r.settings.enabled
        val adult = Feature.ADULT_FILTER in on

        // Settings stays reachable while the clock is wrong, so it can be put right.
        val fixingClock = ClockIntegrityManager.tampered && pkg in SETTINGS_APPS
        if (pkg !in ESSENTIALS && !fixingClock) {
            // With overlapping schedules, an app must be whitelisted by all of them.
            r.schedules.find { pkg !in it.whitelistedPackages && ClockIntegrityManager.isFocusActive(it) }?.let {
                return kick(Hit("Focus Mode Active", "${it.name} (Essentials & Whitelist only)", "Focus Mode"))
            }
        }

        if (pkg.lowercase() in r.apps) return kick(Hit("Blocked App", label(pkg), SOURCE_CUSTOM))
        if (Feature.BROWSERS in on && SupportedBrowsers.isUnsupportedBrowser(this, pkg)) return kick(Hit("Unsupported Browser", label(pkg), "Protection Setting"))

        SocialMediaBlocker.detect(root, pkg, on)?.let { return backOut(it) }
        r.limits[pkg]?.let { checkLimit(pkg, it) }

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

    /** Matches class names and framework picker ids, so the phone's language does not matter. */
    private fun isClockScreen(root: AccessibilityNodeInfo): Boolean {
        // With a wrong clock the person must be able to fix it.
        if (!ClockIntegrityManager.locksActive || ClockIntegrityManager.tampered) return false
        return CLOCK_SCREENS.any { windowClass.contains(it, ignoreCase = true) } ||
            listOf("android:id/datePicker", "android:id/timePicker").any {
                root.findAccessibilityNodeInfosByViewId(it).isNotEmpty()
            }
    }

    /**
     * Targets only the Private DNS editor. Matching any "dns" text would also lock
     * the Wi-Fi and network screens.
     */
    private fun isDnsLocked(root: AccessibilityNodeInfo): Boolean {
        val r = rules.value
        if (Feature.DNS !in r.settings.enabled || TimeDelayManager.isUnlocked(r.dnsRequest)) return false
        val editor = windowClass.contains("PrivateDns", ignoreCase = true) ||
            root.findAccessibilityNodeInfosByViewId(
                "com.android.settings:id/private_dns_mode_provider_hostname"
            ).isNotEmpty() ||
            root.findAccessibilityNodeInfosByText(PrivateDns.HOST)
                .any { it.className == "android.widget.EditText" }
        if (!editor) return false
        val setupGrace = SystemClock.elapsedRealtime() < PrivateDns.allowUntilMs && !PrivateDns.isActive(this)
        return !setupGrace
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

    private fun guardPowerSaver(event: AccessibilityEvent): Boolean {
        if (!XiaomiPowerGuard.isXiaomi()) return false
        val r = rules.value
        if (!XiaomiPowerGuard.isArmed(r.settings.enabled, r.uninstallRequest)) return false
        if (SystemClock.elapsedRealtime() - lastBlock < COOLDOWN_MS) return false
        val target = XiaomiPowerGuard.detect(this, event) ?: return false

        lastBlock = SystemClock.elapsedRealtime()
        performGlobalAction(GLOBAL_ACTION_BACK)
        if (target == XiaomiPowerGuard.Target.BATTERY_SAVER) performGlobalAction(GLOBAL_ACTION_HOME)
        if (event.packageName?.toString() == "com.android.systemui" &&
            android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S
        ) performGlobalAction(GLOBAL_ACTION_DISMISS_NOTIFICATION_SHADE)

        val hit = if (target == XiaomiPowerGuard.Target.BATTERY_SAVER)
            Hit("Ultra Battery Saver Blocked", "Locked by TimeDelay", SOURCE_PROTECTION)
        else Hit("Control Center Edit Blocked", "Editing is locked to keep Ultra Battery Saver removed", SOURCE_PROTECTION)
        handler.postDelayed({ block(hit) }, 300)
        return true
    }

    private fun backOut(type: String) {
        lastBlock = SystemClock.elapsedRealtime()
        performGlobalAction(GLOBAL_ACTION_BACK)
        // Show the overlay after Back has reached the app.
        handler.postDelayed({ block(Hit(type, "In-app feature", "Time Limit"), brief = true) }, 300)
    }

    private fun checkLimit(pkg: String, limit: Int) {
        val mark = "${UsageStatsHelper.startOfDayMs()}:$limit"
        val now = SystemClock.elapsedRealtime()
        val known = overLimit[pkg] == mark
        if (!known && now - (lastUsageCheck[pkg] ?: -30_000L) < 30_000) return
        lastUsageCheck[pkg] = now
        scope.launch {
            val over = known || withContext(Dispatchers.IO) {
                UsageStatsHelper.getTodayUsageMinutes(applicationContext, pkg) >= limit
            }
            if (over && rootInActiveWindow?.packageName?.toString() == pkg &&
                SystemClock.elapsedRealtime() - lastBlock >= COOLDOWN_MS
            ) {
                overLimit[pkg] = mark
                kick(Hit("Daily Limit Reached", "${label(pkg)} (${limit}m daily limit)", "Time Limit"))
            }
        }
    }

    private fun kick(hit: Hit) {
        performGlobalAction(GLOBAL_ACTION_HOME)
        block(hit)
    }

    private fun block(hit: Hit, brief: Boolean = false) {
        lastBlock = SystemClock.elapsedRealtime()
        scope.launch(Dispatchers.IO) {
            val log = AppDatabase.get(applicationContext).blockLog()
            log.insert(BlockLogEntity(type = hit.type, matchedValue = hit.value, source = hit.source))
            log.trim()
        }
        runCatching {
            startService(Intent(this, BlockOverlayService::class.java)
                .putExtra(BlockOverlayService.EXTRA_BRIEF, brief)
                .putExtra(BlockOverlayService.EXTRA_BLOCK_TYPE, hit.type)
                .putExtra(BlockOverlayService.EXTRA_MATCHED_VALUE, if (hit.type == "DNS Protection Active" || hit.type.startsWith("Ultra") || hit.type.startsWith("Control Center") || hit.type.startsWith("Clock")) hit.value else "${hit.value}\nSource: ${hit.source}"))
        }
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        scope.cancel()
        runCatching { unregisterReceiver(packageReceiver) }
        runCatching { unregisterReceiver(timeReceiver) }
        super.onDestroy()
    }

    private companion object {
        const val COOLDOWN_MS = 1200L
        const val SOURCE_PROTECTION = "Protection Setting"
        const val MAX_NODES = 300
        const val MAX_DEPTH = 25
        val CLOCK_SCREENS = listOf("DateTimeSettings", "DatePicker", "TimePicker", "SetTimeZone")
        val SETTINGS_APPS = setOf("com.android.settings", "com.samsung.android.settings")
        val ESSENTIALS = setOf(
            "android", "com.android.intentresolver", "com.android.phone", "com.android.server.telecom",
            "com.android.emergency", "com.google.android.dialer", "com.android.dialer", "com.samsung.android.dialer",
            "com.android.incallui", "com.samsung.android.incallui", "com.android.contacts",
            "com.google.android.deskclock", "com.android.deskclock", "com.sec.android.app.clockpackage",
            "com.coloros.alarmclock", "com.oneplus.deskclock", "com.whatsapp", "com.whatsapp.w4b"
        )
        val GUARDED = setOf(
            "com.android.settings", "com.samsung.android.settings", "com.samsung.accessibility", "com.miui.securitycenter",
            "com.samsung.android.lool", "com.coloros.safecenter", "com.vivo.permissionmanager"
        )
    }
}
