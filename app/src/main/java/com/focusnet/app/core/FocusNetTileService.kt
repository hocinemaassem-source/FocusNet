package com.focusnet.app.core

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import com.focusnet.app.MainActivity
import com.focusnet.app.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

class FocusNetTileService : TileService() {

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var stateJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        stateJob?.cancel()
        stateJob = tileScope.launch {
            combine(
                VpnStateHolder.isRunning,
                VpnStateHolder.currentAllowedAppName
            ) { running, appName ->
                running to appName
            }.collect { (running, appName) ->
                updateTileUi(isRunning = running, allowedAppName = appName)
            }
        }
    }

    override fun onStopListening() {
        stateJob?.cancel()
        stateJob = null
        super.onStopListening()
    }

    override fun onClick() {
        super.onClick()
        if (VpnStateHolder.isRunning.value) {
            startService(BlackholeVpnService.stopIntent(this))
            updateTileUi(isRunning = false, allowedAppName = null)
            return
        }

        val hasVpn = PermissionHelper.hasVpnPermission(this)
        val hasUsage = PermissionHelper.hasUsageStatsPermission(this)

        if (!hasVpn || !hasUsage) {
            openMainActivityCleanly()
            return
        }

        ContextCompat.startForegroundService(this, BlackholeVpnService.startIntent(this))
        updateTileUi(isRunning = true, allowedAppName = VpnStateHolder.currentAllowedAppName.value)
    }

    override fun onDestroy() {
        stateJob?.cancel()
        tileScope.cancel()
        super.onDestroy()
    }

    private fun updateTileUi(isRunning: Boolean, allowedAppName: String?) {
        val tile = qsTile ?: return
        tile.state = if (isRunning) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                !isRunning -> getString(R.string.tile_subtitle_off)
                !allowedAppName.isNullOrBlank() -> allowedAppName
                else -> getString(R.string.tile_subtitle_all_blocked)
            }
        }
        tile.updateTile()
    }

    private fun openMainActivityCleanly() {
        val launchIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val pendingIntent = PendingIntent.getActivity(
                this,
                TILE_OPEN_APP_REQUEST_CODE,
                launchIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pendingIntent)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(launchIntent)
        }
    }

    companion object {
        private const val TILE_OPEN_APP_REQUEST_CODE = 2001
    }
}
