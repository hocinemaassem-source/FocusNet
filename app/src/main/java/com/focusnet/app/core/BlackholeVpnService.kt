package com.focusnet.app.core

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.focusnet.app.MainActivity
import com.focusnet.app.R
import com.focusnet.app.data.FocusNetSettings
import com.focusnet.app.data.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.FileInputStream
import java.io.IOException

class BlackholeVpnService : VpnService() {

    private lateinit var settingsRepository: SettingsRepository
    private lateinit var foregroundAppMonitor: ForegroundAppMonitor
    private lateinit var notificationManager: NotificationManager
    private lateinit var powerManager: PowerManager

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val vpnMutex = Mutex()

    private var vpnInterface: ParcelFileDescriptor? = null
    private var packetDrainJob: Job? = null
    private var pollingJob: Job? = null
    private var settingsJob: Job? = null

    private var isScreenReceiverRegistered = false

    @Volatile
    private var isScreenInteractive: Boolean = true

    @Volatile
    private var currentSettings: FocusNetSettings = FocusNetSettings()

    private var hasEstablishedTunnel: Boolean = false
    private var lastAppliedPackage: String? = null
    private var lastAppliedWhitelist: Set<String> = emptySet()

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenInteractive = false
                    if (currentSettings.blockOnScreenOff) {
                        pausePolling()
                        foregroundAppMonitor.reset()
                        serviceScope.launch {
                            applyVpnState(
                                activeAppPackage = null,
                                whitelist = currentSettings.whitelistedPackages
                            )
                        }
                    }
                }

                Intent.ACTION_SCREEN_ON,
                Intent.ACTION_USER_PRESENT -> {
                    isScreenInteractive = powerManager.isInteractive
                    if (VpnStateHolder.isRunning.value) {
                        startOrResumePolling()
                    }
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        settingsRepository = SettingsRepository(applicationContext)
        foregroundAppMonitor = ForegroundAppMonitor(applicationContext)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
        isScreenInteractive = powerManager.isInteractive
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopProtectionAndService()
                return START_NOT_STICKY
            }

            ACTION_START, null -> {
                startProtection()
                return START_STICKY
            }
        }
        return START_STICKY
    }

    override fun onRevoke() {
        serviceScope.launch {
            settingsRepository.setProtectionEnabled(false)
        }
        stopProtectionAndService()
        super.onRevoke()
    }

    override fun onDestroy() {
        unregisterScreenReceiver()
        pausePolling()
        settingsJob?.cancel()
        closeTunnelSync()
        VpnStateHolder.updateRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun startProtection() {
        startForegroundCompat(buildNotification(allowedAppName = null))
        registerScreenReceiverIfNeeded()
        VpnStateHolder.updateRunning(true)

        if (settingsJob?.isActive != true) {
            settingsJob = serviceScope.launch {
                val initialSettings = settingsRepository.settingsFlow.first()
                currentSettings = initialSettings
                settingsRepository.setProtectionEnabled(true)

                foregroundAppMonitor.refreshDynamicCaches()
                isScreenInteractive = powerManager.isInteractive

                val initialApp = if (isScreenInteractive || !initialSettings.blockOnScreenOff) {
                    foregroundAppMonitor.getCurrentForegroundPackage()
                } else {
                    null
                }
                applyVpnState(
                    activeAppPackage = initialApp,
                    whitelist = initialSettings.whitelistedPackages
                )

                if (isScreenInteractive || !initialSettings.blockOnScreenOff) {
                    startOrResumePolling()
                }

                settingsRepository.settingsFlow.collect { updated ->
                    val previous = currentSettings
                    currentSettings = updated

                    if (updated.whitelistedPackages != previous.whitelistedPackages) {
                        val effectiveActive = if (isScreenInteractive || !updated.blockOnScreenOff) {
                            lastAppliedPackage
                        } else {
                            null
                        }
                        applyVpnState(
                            activeAppPackage = effectiveActive,
                            whitelist = updated.whitelistedPackages
                        )
                    }

                    if (!isScreenInteractive) {
                        if (updated.blockOnScreenOff) {
                            pausePolling()
                            foregroundAppMonitor.reset()
                            applyVpnState(
                                activeAppPackage = null,
                                whitelist = updated.whitelistedPackages
                            )
                        } else if (pollingJob?.isActive != true) {
                            startOrResumePolling()
                        }
                    }
                }
            }
        }
    }

    private fun stopProtectionAndService() {
        unregisterScreenReceiver()
        pausePolling()
        settingsJob?.cancel()
        settingsJob = null

        serviceScope.launch {
            settingsRepository.setProtectionEnabled(false)
            vpnMutex.withLock {
                closeTunnelLocked()
            }
            VpnStateHolder.updateRunning(false)
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
    }

    private fun startOrResumePolling() {
        if (pollingJob?.isActive == true) {
            return
        }
        pollingJob = serviceScope.launch {
            while (isActive) {
                val settings = currentSettings
                if (!isScreenInteractive && settings.blockOnScreenOff) {
                    break
                }

                val activeApp = foregroundAppMonitor.getCurrentForegroundPackage()
                applyVpnState(
                    activeAppPackage = activeApp,
                    whitelist = settings.whitelistedPackages
                )

                val delayMs = settings.pollingIntervalMs.coerceAtLeast(
                    SettingsRepository.MIN_POLLING_INTERVAL_MS
                )
                delay(delayMs)
            }
        }
    }

    private fun pausePolling() {
        pollingJob?.cancel()
        pollingJob = null
    }

    private suspend fun applyVpnState(
        activeAppPackage: String?,
        whitelist: Set<String>
    ) {
        val effectivePackage = if (isScreenInteractive || !currentSettings.blockOnScreenOff) {
            activeAppPackage
        } else {
            null
        }

        vpnMutex.withLock {
            // ANTI-LOOP RULE: Rebuild the VPN ONLY when the active app or whitelist actually changes
            // (or when no tunnel has been established yet).
            if (
                hasEstablishedTunnel &&
                effectivePackage == lastAppliedPackage &&
                whitelist == lastAppliedWhitelist
            ) {
                return
            }

            rebuildTunnelLocked(
                activeAppPackage = effectivePackage,
                whitelist = whitelist
            )
        }
    }

    private fun rebuildTunnelLocked(
        activeAppPackage: String?,
        whitelist: Set<String>
    ) {
        // Close previous ParcelFileDescriptor cleanly BEFORE establishing the new tunnel.
        closeTunnelLocked()

        val builder = Builder()
            .addAddress(VPN_IPV4_ADDRESS, 32)
            .addRoute(VPN_IPV4_ROUTE, 0)
            .addAddress(VPN_IPV6_ADDRESS, 128)
            .addRoute(VPN_IPV6_ROUTE, 0)
            .addDnsServer(VPN_DNS_SERVER)
            .setSession(VPN_SESSION_NAME)
            .setBlocking(true)

        val allowedPackages = buildSet {
            if (activeAppPackage != null && isScreenInteractive) {
                add(activeAppPackage)
            }
            addAll(whitelist)
        }

        for (pkg in allowedPackages) {
            try {
                builder.addDisallowedApplication(pkg)
            } catch (_: PackageManager.NameNotFoundException) {
                // Ignore uninstalled or inaccessible package names safely.
            }
        }

        val established = try {
            builder.establish()
        } catch (_: IllegalStateException) {
            null
        } catch (_: SecurityException) {
            null
        }

        if (established == null) {
            hasEstablishedTunnel = false
            return
        }

        vpnInterface = established
        hasEstablishedTunnel = true
        lastAppliedPackage = activeAppPackage
        lastAppliedWhitelist = whitelist

        startPacketDrainLoop(established)

        val displayName = activeAppPackage?.let { foregroundAppMonitor.resolveAppLabel(it) }
        VpnStateHolder.updateAllowedApp(
            packageName = activeAppPackage,
            appName = displayName
        )
        notificationManager.notify(NOTIFICATION_ID, buildNotification(allowedAppName = displayName))
    }

    private fun startPacketDrainLoop(pfd: ParcelFileDescriptor) {
        packetDrainJob?.cancel()
        packetDrainJob = serviceScope.launch(Dispatchers.IO) {
            val buffer = ByteArray(TUN_BUFFER_SIZE)
            try {
                FileInputStream(pfd.fileDescriptor).use { inputStream ->
                    while (isActive) {
                        val bytesRead = inputStream.read(buffer)
                        if (bytesRead < 0) {
                            break
                        }
                        // Intentionally discard all packets (Blackhole VPN sink).
                    }
                }
            } catch (_: CancellationException) {
                // Normal cancellation during tunnel rebuild or service shutdown.
            } catch (_: IOException) {
                // Expected when ParcelFileDescriptor is closed before establishing a new tunnel.
            }
        }
    }

    private fun closeTunnelLocked() {
        packetDrainJob?.cancel()
        packetDrainJob = null

        val previous = vpnInterface
        vpnInterface = null
        if (previous != null) {
            try {
                previous.close()
            } catch (_: IOException) {
                // Best-effort cleanup of the previous TUN descriptor.
            }
        }
        hasEstablishedTunnel = false
    }

    private fun closeTunnelSync() {
        closeTunnelLocked()
    }

    private fun registerScreenReceiverIfNeeded() {
        if (isScreenReceiverRegistered) {
            return
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(screenStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(screenStateReceiver, filter)
        }
        isScreenReceiverRegistered = true
    }

    private fun unregisterScreenReceiver() {
        if (!isScreenReceiverRegistered) {
            return
        }
        try {
            unregisterReceiver(screenStateReceiver)
        } catch (_: IllegalArgumentException) {
            // Receiver already unregistered.
        }
        isScreenReceiverRegistered = false
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.vpn_notification_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.vpn_notification_channel_description)
                setShowBadge(false)
                enableLights(false)
                enableVibration(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(allowedAppName: String?): Notification {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (allowedAppName.isNullOrBlank()) {
            getString(R.string.vpn_notification_all_blocked)
        } else {
            getString(R.string.vpn_notification_allowed_format, allowedAppName)
        }

        return NotificationCompat.Builder(this, NOTIFICATION_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(contentText)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(pendingIntent)
            .build()
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val ACTION_START = "com.focusnet.app.action.START_VPN"
        const val ACTION_STOP = "com.focusnet.app.action.STOP_VPN"

        private const val NOTIFICATION_CHANNEL_ID = "focusnet_vpn_channel"
        private const val NOTIFICATION_ID = 1001

        private const val VPN_IPV4_ADDRESS = "10.10.10.2"
        private const val VPN_IPV4_ROUTE = "0.0.0.0"
        private const val VPN_IPV6_ADDRESS = "fd00:1:fd00:1:fd00:1:fd00:1"
        private const val VPN_IPV6_ROUTE = "::"
        private const val VPN_DNS_SERVER = "10.10.10.1"
        private const val VPN_SESSION_NAME = "FocusNet"
        private const val TUN_BUFFER_SIZE = 32_767

        fun startIntent(context: Context): Intent =
            Intent(context, BlackholeVpnService::class.java).setAction(ACTION_START)

        fun stopIntent(context: Context): Intent =
            Intent(context, BlackholeVpnService::class.java).setAction(ACTION_STOP)
    }
}
