package com.focusnet.app

import android.Manifest
import android.app.Activity
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Rule
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.focusnet.app.core.BlackholeVpnService
import com.focusnet.app.core.PermissionHelper
import com.focusnet.app.core.VpnStateHolder
import com.focusnet.app.data.FocusNetSettings
import com.focusnet.app.data.SettingsRepository
import com.focusnet.app.ui.screens.HomeScreen
import com.focusnet.app.ui.screens.SettingsScreen
import com.focusnet.app.ui.screens.WhitelistScreen
import com.focusnet.app.ui.theme.FocusNetTheme
import kotlinx.coroutines.launch

private enum class FocusNetTab(
    val labelRes: Int,
    val icon: ImageVector
) {
    Home(R.string.nav_home, Icons.Default.Home),
    Whitelist(R.string.nav_whitelist, Icons.AutoMirrored.Filled.Rule),
    Settings(R.string.nav_settings, Icons.Default.Settings)
}

class MainActivity : ComponentActivity() {

    private lateinit var settingsRepository: SettingsRepository

    private var startVpnAfterConsent = false
    private var permissionRefreshTick by mutableStateOf(0)

    private val vpnConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        permissionRefreshTick++
        if (result.resultCode == Activity.RESULT_OK && startVpnAfterConsent) {
            startVpnAfterConsent = false
            startVpnService()
        } else {
            startVpnAfterConsent = false
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        permissionRefreshTick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        settingsRepository = SettingsRepository(applicationContext)
        enableEdgeToEdge()

        setContent {
            FocusNetTheme {
                FocusNetApp(
                    settingsRepository = settingsRepository,
                    permissionRefreshTick = permissionRefreshTick,
                    onRefreshPermissions = { permissionRefreshTick++ },
                    onToggleProtection = { isCurrentlyRunning ->
                        if (isCurrentlyRunning) {
                            stopVpnService()
                        } else {
                            requestVpnAndStart()
                        }
                    },
                    onRequestVpnPermission = { requestVpnConsentOnly() },
                    onRequestUsageAccess = { openUsageAccessSettings() },
                    onRequestNotificationPermission = { requestNotificationsPermission() },
                    onRequestBatteryOptimization = { requestBatteryOptimizationExemption() }
                )
            }
        }
    }

    private fun requestVpnAndStart() {
        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent != null) {
            startVpnAfterConsent = true
            vpnConsentLauncher.launch(prepareIntent)
        } else {
            startVpnService()
        }
    }

    private fun requestVpnConsentOnly() {
        val prepareIntent = VpnService.prepare(this)
        if (prepareIntent != null) {
            startVpnAfterConsent = false
            vpnConsentLauncher.launch(prepareIntent)
        } else {
            permissionRefreshTick++
        }
    }

    private fun openUsageAccessSettings() {
        try {
            startActivity(PermissionHelper.usageAccessSettingsIntent())
        } catch (_: Exception) {
            // Device settings activity unavailable.
        }
    }

    private fun requestNotificationsPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) ||
                !PermissionHelper.hasNotificationPermission(this)
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                startActivity(PermissionHelper.appNotificationSettingsIntent(this))
            }
        }
    }

    private fun requestBatteryOptimizationExemption() {
        try {
            startActivity(PermissionHelper.batteryOptimizationIntent(this))
        } catch (_: Exception) {
            // Ignore if OEM blocks direct dialog.
        }
    }

    private fun startVpnService() {
        ContextCompat.startForegroundService(
            this,
            BlackholeVpnService.startIntent(this)
        )
    }

    private fun stopVpnService() {
        startService(BlackholeVpnService.stopIntent(this))
    }
}

@Composable
private fun FocusNetApp(
    settingsRepository: SettingsRepository,
    permissionRefreshTick: Int,
    onRefreshPermissions: () -> Unit,
    onToggleProtection: (Boolean) -> Unit,
    onRequestVpnPermission: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestBatteryOptimization: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val coroutineScope = rememberCoroutineScope()

    var currentTab by rememberSaveable { mutableStateOf(FocusNetTab.Home) }

    // Re-check all permissions automatically whenever the user returns from system settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                onRefreshPermissions()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Handle Android hardware Back button cleanly: return to Home before exiting.
    BackHandler(enabled = currentTab != FocusNetTab.Home) {
        currentTab = FocusNetTab.Home
    }

    val isRunning by VpnStateHolder.isRunning.collectAsState()
    val currentAllowedPackage by VpnStateHolder.currentAllowedPackage.collectAsState()
    val currentAllowedAppName by VpnStateHolder.currentAllowedAppName.collectAsState()
    val settings by settingsRepository.settingsFlow.collectAsState(initial = FocusNetSettings())

    val permissionStatus = remember(permissionRefreshTick) {
        PermissionHelper.checkAll(context)
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar {
                FocusNetTab.entries.forEach { tab ->
                    NavigationBarItem(
                        selected = currentTab == tab,
                        onClick = { currentTab = tab },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = stringResource(tab.labelRes)
                            )
                        },
                        label = { Text(text = stringResource(tab.labelRes)) }
                    )
                }
            }
        }
    ) { innerPadding ->
        val contentModifier = Modifier.padding(innerPadding)
        when (currentTab) {
            FocusNetTab.Home -> HomeScreen(
                isRunning = isRunning,
                currentAllowedPackage = currentAllowedPackage,
                currentAllowedAppName = currentAllowedAppName,
                permissionStatus = permissionStatus,
                onToggleProtection = { onToggleProtection(isRunning) },
                onRequestVpnPermission = onRequestVpnPermission,
                onRequestUsageAccess = onRequestUsageAccess,
                onRequestNotificationPermission = onRequestNotificationPermission,
                onRequestBatteryOptimization = onRequestBatteryOptimization,
                modifier = contentModifier
            )

            FocusNetTab.Whitelist -> WhitelistScreen(
                whitelistedPackages = settings.whitelistedPackages,
                onTogglePackage = { packageName, whitelisted ->
                    coroutineScope.launch {
                        if (whitelisted) {
                            settingsRepository.addWhitelistedPackage(packageName)
                        } else {
                            settingsRepository.removeWhitelistedPackage(packageName)
                        }
                    }
                },
                modifier = contentModifier
            )

            FocusNetTab.Settings -> SettingsScreen(
                blockOnScreenOff = settings.blockOnScreenOff,
                pollingIntervalMs = settings.pollingIntervalMs,
                onBlockOnScreenOffChange = { enabled ->
                    coroutineScope.launch {
                        settingsRepository.setBlockOnScreenOff(enabled)
                    }
                },
                onPollingIntervalChange = { intervalMs ->
                    coroutineScope.launch {
                        settingsRepository.setPollingIntervalMs(intervalMs)
                    }
                },
                modifier = contentModifier
            )
        }
    }
}
