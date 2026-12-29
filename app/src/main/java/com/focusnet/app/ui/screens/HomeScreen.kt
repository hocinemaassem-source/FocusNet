package com.focusnet.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.focusnet.app.R
import com.focusnet.app.core.InstalledAppsRepository
import com.focusnet.app.core.PermissionStatus
import com.focusnet.app.ui.theme.LocalFocusNetColors

@Composable
fun HomeScreen(
    isRunning: Boolean,
    currentAllowedPackage: String?,
    currentAllowedAppName: String?,
    permissionStatus: PermissionStatus,
    onToggleProtection: () -> Unit,
    onRequestVpnPermission: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestBatteryOptimization: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val statusColors = LocalFocusNetColors.current

    var allowedAppIcon by remember { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(currentAllowedPackage) {
        allowedAppIcon = if (currentAllowedPackage != null) {
            InstalledAppsRepository.loadAppIcon(context, currentAllowedPackage)
        } else {
            null
        }
    }

    val buttonContainerColor by animateColorAsState(
        targetValue = if (isRunning) statusColors.active else MaterialTheme.colorScheme.surfaceVariant,
        animationSpec = tween(durationMillis = 300),
        label = "vpnButtonBg"
    )
    val buttonRingColor by animateColorAsState(
        targetValue = if (isRunning) statusColors.activeContainer else MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
        animationSpec = tween(durationMillis = 300),
        label = "vpnButtonRing"
    )
    val buttonContentColor by animateColorAsState(
        targetValue = if (isRunning) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
        animationSpec = tween(durationMillis = 300),
        label = "vpnButtonFg"
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Header
        Text(
            text = stringResource(R.string.app_name),
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = stringResource(R.string.app_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(28.dp))

        // Large circular Start / Stop toggle button with outer animated ring
        Box(
            modifier = Modifier
                .size(196.dp)
                .clip(CircleShape)
                .background(buttonRingColor)
                .padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .clickable(
                        role = Role.Button,
                        onClick = onToggleProtection
                    ),
                shape = CircleShape,
                color = buttonContainerColor,
                shadowElevation = if (isRunning) 8.dp else 2.dp
            ) {
                Column(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(
                        imageVector = Icons.Default.PowerSettingsNew,
                        contentDescription = stringResource(
                            if (isRunning) R.string.home_action_stop else R.string.home_action_start
                        ),
                        modifier = Modifier.size(56.dp),
                        tint = buttonContentColor
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = stringResource(
                            if (isRunning) R.string.home_action_stop else R.string.home_action_start
                        ),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = buttonContentColor
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(28.dp))

        // Live Status Card
        LiveStatusCard(
            isRunning = isRunning,
            currentAllowedAppName = currentAllowedAppName,
            allowedAppIcon = allowedAppIcon
        )

        // Compact Permission Checklist Card (only shown when any permission is missing)
        if (!permissionStatus.allGranted) {
            Spacer(modifier = Modifier.height(16.dp))
            PermissionChecklistCard(
                status = permissionStatus,
                onRequestVpnPermission = onRequestVpnPermission,
                onRequestUsageAccess = onRequestUsageAccess,
                onRequestNotificationPermission = onRequestNotificationPermission,
                onRequestBatteryOptimization = onRequestBatteryOptimization
            )
        }

        Spacer(modifier = Modifier.height(16.dp))
    }
}

@Composable
private fun LiveStatusCard(
    isRunning: Boolean,
    currentAllowedAppName: String?,
    allowedAppIcon: ImageBitmap?
) {
    val statusColors = LocalFocusNetColors.current
    val hasAllowedApp = isRunning && !currentAllowedAppName.isNullOrBlank()

    val badgeContainer = when {
        !isRunning -> MaterialTheme.colorScheme.surfaceVariant
        hasAllowedApp -> statusColors.activeContainer
        else -> statusColors.blockedContainer
    }
    val badgeContent = when {
        !isRunning -> MaterialTheme.colorScheme.onSurfaceVariant
        hasAllowedApp -> statusColors.onActiveContainer
        else -> statusColors.onBlockedContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.home_allowed_app_label),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Surface(
                    shape = RoundedCornerShape(50),
                    color = badgeContainer
                ) {
                    Text(
                        text = stringResource(
                            if (isRunning) R.string.home_status_active else R.string.home_status_inactive
                        ),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = badgeContent,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (hasAllowedApp && allowedAppIcon != null) {
                    Image(
                        bitmap = allowedAppIcon,
                        contentDescription = currentAllowedAppName,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                if (hasAllowedApp) statusColors.activeContainer
                                else statusColors.blockedContainer
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (hasAllowedApp) Icons.Default.Security else Icons.Default.Block,
                            contentDescription = null,
                            tint = if (hasAllowedApp) statusColors.active else statusColors.blocked,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Text(
                    text = if (hasAllowedApp) {
                        currentAllowedAppName!!
                    } else {
                        stringResource(R.string.home_no_app_allowed)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

private data class MissingPermissionItem(
    val icon: ImageVector,
    val titleRes: Int,
    val descRes: Int,
    val onAction: () -> Unit
)

@Composable
private fun PermissionChecklistCard(
    status: PermissionStatus,
    onRequestVpnPermission: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onRequestBatteryOptimization: () -> Unit
) {
    val statusColors = LocalFocusNetColors.current

    val missingItems = buildList {
        if (!status.vpnGranted) {
            add(
                MissingPermissionItem(
                    icon = Icons.Default.VpnKey,
                    titleRes = R.string.perm_vpn_title,
                    descRes = R.string.perm_vpn_desc,
                    onAction = onRequestVpnPermission
                )
            )
        }
        if (!status.usageAccessGranted) {
            add(
                MissingPermissionItem(
                    icon = Icons.Default.Apps,
                    titleRes = R.string.perm_usage_title,
                    descRes = R.string.perm_usage_desc,
                    onAction = onRequestUsageAccess
                )
            )
        }
        if (!status.notificationsGranted) {
            add(
                MissingPermissionItem(
                    icon = Icons.Default.Notifications,
                    titleRes = R.string.perm_notifications_title,
                    descRes = R.string.perm_notifications_desc,
                    onAction = onRequestNotificationPermission
                )
            )
        }
        if (!status.batteryOptimizationIgnored) {
            add(
                MissingPermissionItem(
                    icon = Icons.Default.BatterySaver,
                    titleRes = R.string.perm_battery_title,
                    descRes = R.string.perm_battery_desc,
                    onAction = onRequestBatteryOptimization
                )
            )
        }
    }

    if (missingItems.isEmpty()) return

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, statusColors.warning.copy(alpha = 0.55f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.WarningAmber,
                    contentDescription = null,
                    tint = statusColors.warning,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.home_permissions_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            missingItems.forEachIndexed { index, item ->
                if (index > 0) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp),
                        color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f)
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = item.icon,
                        contentDescription = null,
                        tint = statusColors.warning,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(item.titleRes),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = stringResource(item.descRes),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Button(
                        onClick = item.onAction,
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = statusColors.warningContainer,
                            contentColor = statusColors.onWarningContainer
                        )
                    ) {
                        Text(
                            text = stringResource(R.string.home_permissions_grant),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}
