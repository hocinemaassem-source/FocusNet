package com.focusnet.app.core

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.view.inputmethod.InputMethodManager

class ForegroundAppMonitor(context: Context) {

    private val appContext: Context = context.applicationContext
    private val packageManager: PackageManager = appContext.packageManager
    private val usageStatsManager: UsageStatsManager? =
        appContext.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
    private val inputMethodManager: InputMethodManager? =
        appContext.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager

    private val ownPackageName: String = appContext.packageName

    @Volatile
    private var lastValidForegroundPackage: String? = null

    @Volatile
    private var cachedLauncherPackages: Set<String> = resolveHomeLauncherPackages()

    @Volatile
    private var cachedInputMethodPackages: Set<String> = resolveInputMethodPackages()

    @Volatile
    private var lastCacheRefreshMs: Long = System.currentTimeMillis()

    fun refreshDynamicCaches() {
        cachedLauncherPackages = resolveHomeLauncherPackages()
        cachedInputMethodPackages = resolveInputMethodPackages()
        lastCacheRefreshMs = System.currentTimeMillis()
    }

    fun reset() {
        lastValidForegroundPackage = null
    }

    /**
     * Queries UsageStatsManager over the last 5 seconds for the latest foreground resume event.
     *
     * Returns:
     * - The package name of the currently active user app.
     * - `null` if the user is on a Home Launcher or inside FocusNet itself (meaning block all apps).
     * - Preserves the last valid foreground package if only transient overlays/IMEs appeared or
     *   if no new resume event happened during the 5-second window while staying in the same app.
     */
    fun getCurrentForegroundPackage(): String? {
        val manager = usageStatsManager ?: return null
        val now = System.currentTimeMillis()

        if (now - lastCacheRefreshMs >= CACHE_REFRESH_INTERVAL_MS) {
            refreshDynamicCaches()
        }

        val events = manager.queryEvents(now - QUERY_WINDOW_MS, now) ?: return lastValidForegroundPackage
        val event = UsageEvents.Event()

        var latestTimestamp = -1L
        var latestRelevantPackage: String? = null

        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (!isForegroundResumeEvent(event.eventType)) {
                continue
            }

            val pkg = event.packageName
            if (pkg.isNullOrBlank()) {
                continue
            }

            if (isTransientOverlayOrIme(pkg)) {
                continue
            }

            if (event.timeStamp >= latestTimestamp) {
                latestTimestamp = event.timeStamp
                latestRelevantPackage = pkg
            }
        }

        if (latestRelevantPackage == null) {
            return lastValidForegroundPackage
        }

        if (latestRelevantPackage == ownPackageName || latestRelevantPackage in cachedLauncherPackages) {
            lastValidForegroundPackage = null
            return null
        }

        lastValidForegroundPackage = latestRelevantPackage
        return latestRelevantPackage
    }

    fun resolveAppLabel(packageName: String): String {
        return try {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(0L)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(packageName, 0)
            }
            packageManager.getApplicationLabel(appInfo).toString().ifBlank { packageName }
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    private fun isForegroundResumeEvent(eventType: Int): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            eventType == UsageEvents.Event.ACTIVITY_RESUMED
        } else {
            @Suppress("DEPRECATION")
            eventType == UsageEvents.Event.MOVE_TO_FOREGROUND
        }
    }

    private fun isTransientOverlayOrIme(packageName: String): Boolean {
        if (packageName in IGNORED_SYSTEM_PACKAGES) {
            return true
        }
        if (packageName.contains("permissioncontroller", ignoreCase = true)) {
            return true
        }
        if (packageName in cachedInputMethodPackages) {
            return true
        }
        return false
    }

    private fun resolveHomeLauncherPackages(): Set<String> {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.queryIntentActivities(
                homeIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
            )
        } else {
            @Suppress("DEPRECATION")
            packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_ALL)
        }

        return resolved
            .mapNotNull { it.activityInfo?.packageName }
            .filter { it.isNotBlank() }
            .toSet()
    }

    private fun resolveInputMethodPackages(): Set<String> {
        val imm = inputMethodManager ?: return emptySet()
        return try {
            imm.inputMethodList
                .mapNotNull { it.packageName }
                .filter { it.isNotBlank() }
                .toSet()
        } catch (_: Exception) {
            emptySet()
        }
    }

    companion object {
        private const val QUERY_WINDOW_MS = 5_000L
        private const val CACHE_REFRESH_INTERVAL_MS = 60_000L

        private val IGNORED_SYSTEM_PACKAGES = setOf(
            "com.android.systemui",
            "com.oplus.systemui",
            "android",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller"
        )
    }
}
