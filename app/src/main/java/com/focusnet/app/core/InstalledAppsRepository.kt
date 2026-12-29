package com.focusnet.app.core

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator
import java.util.Locale

data class InstalledAppInfo(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?
)

object InstalledAppsRepository {

    private const val ICON_SIZE_PX = 96

    suspend fun loadLaunchableUserApps(context: Context): List<InstalledAppInfo> =
        withContext(Dispatchers.IO) {
            val pm = context.packageManager
            val ownPackage = context.packageName
            val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

            val resolvedActivities = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(
                    launcherIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_ALL.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(launcherIntent, PackageManager.MATCH_ALL)
            }

            val uniqueByPackage = LinkedHashMap<String, InstalledAppInfo>()
            for (resolveInfo in resolvedActivities) {
                val pkg = resolveInfo.activityInfo?.packageName ?: continue
                if (pkg.isBlank() || pkg == ownPackage || uniqueByPackage.containsKey(pkg)) {
                    continue
                }

                val label = resolveInfo.loadLabel(pm)?.toString()?.trim().orEmpty().ifBlank { pkg }
                val iconBitmap = try {
                    resolveInfo.loadIcon(pm)?.toImageBitmap(ICON_SIZE_PX)
                } catch (_: Exception) {
                    null
                }

                uniqueByPackage[pkg] = InstalledAppInfo(
                    packageName = pkg,
                    label = label,
                    icon = iconBitmap
                )
            }

            val collator = Collator.getInstance(Locale.getDefault()).apply {
                strength = Collator.PRIMARY
            }

            uniqueByPackage.values.sortedWith { a, b ->
                val byLabel = collator.compare(a.label, b.label)
                if (byLabel != 0) byLabel else a.packageName.compareTo(b.packageName)
            }
        }

    suspend fun loadAppIcon(context: Context, packageName: String): ImageBitmap? =
        withContext(Dispatchers.IO) {
            try {
                context.packageManager
                    .getApplicationIcon(packageName)
                    .toImageBitmap(ICON_SIZE_PX)
            } catch (_: PackageManager.NameNotFoundException) {
                null
            } catch (_: Exception) {
                null
            }
        }

    private fun Drawable.toImageBitmap(sizePx: Int): ImageBitmap {
        if (this is BitmapDrawable && bitmap != null) {
            val scaled = if (bitmap.width > sizePx || bitmap.height > sizePx) {
                Bitmap.createScaledBitmap(bitmap, sizePx, sizePx, true)
            } else {
                bitmap
            }
            return scaled.asImageBitmap()
        }

        val width = intrinsicWidth.takeIf { it > 0 }?.coerceAtMost(sizePx) ?: sizePx
        val height = intrinsicHeight.takeIf { it > 0 }?.coerceAtMost(sizePx) ?: sizePx
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        setBounds(0, 0, canvas.width, canvas.height)
        draw(canvas)
        return bitmap.asImageBitmap()
    }
}
