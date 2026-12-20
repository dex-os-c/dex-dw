package com.dex.dw.data.system

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.dex.dw.domain.model.AppCategory
import com.dex.dw.domain.model.InstalledAppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstalledAppsProvider(private val context: Context) {

    private val iconCache = LruCache<String, ImageBitmap>(120)

    suspend fun getInstalledApps(
        categoryOverrides: Map<String, AppCategory> = emptyMap(),
        includeSystemApps: Boolean = false
    ): List<InstalledAppInfo> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launcherPackages = pm.queryIntentActivities(launcherIntent, 0)
            .mapNotNull { it.activityInfo?.packageName }
            .toSet()

        val applications = pm.getInstalledApplications(PackageManager.GET_META_DATA)
        applications.mapNotNull { appInfo ->
            if (appInfo.packageName == context.packageName) return@mapNotNull null

            val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            val hasLauncher = appInfo.packageName in launcherPackages
            if (!includeSystemApps && isSystem && !hasLauncher) {
                return@mapNotNull null
            }

            val label = runCatching {
                pm.getApplicationLabel(appInfo).toString()
            }.getOrDefault(appInfo.packageName)

            val systemCat = mapAndroidCategory(appInfo)
            val effectiveCat = categoryOverrides[appInfo.packageName] ?: systemCat

            InstalledAppInfo(
                packageName = appInfo.packageName,
                appName = label,
                systemCategory = systemCat,
                effectiveCategory = effectiveCat,
                isSystemApp = isSystem,
                hasLauncherEntry = hasLauncher
            )
        }.sortedBy { it.appName.lowercase() }
    }

    suspend fun getAppName(packageName: String): String = withContext(Dispatchers.IO) {
        runCatching {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(packageName, 0)
            pm.getApplicationLabel(info).toString()
        }.getOrDefault(packageName)
    }

    suspend fun getAppCategory(
        packageName: String,
        overrideCategory: AppCategory? = null
    ): AppCategory = withContext(Dispatchers.IO) {
        if (overrideCategory != null) return@withContext overrideCategory
        runCatching {
            val info = context.packageManager.getApplicationInfo(packageName, 0)
            mapAndroidCategory(info)
        }.getOrDefault(AppCategory.OTHER)
    }

    suspend fun getAppIcon(packageName: String): ImageBitmap? = withContext(Dispatchers.IO) {
        iconCache.get(packageName)?.let { return@withContext it }
        runCatching {
            val drawable = context.packageManager.getApplicationIcon(packageName)
            val bitmap = drawableToBitmap(drawable).asImageBitmap()
            iconCache.put(packageName, bitmap)
            bitmap
        }.getOrNull()
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return drawable.bitmap
        }
        val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: 96
        val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: 96
        val bitmap = Bitmap.createBitmap(width.coerceAtMost(128), height.coerceAtMost(128), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bitmap
    }

    companion object {
        fun mapAndroidCategory(appInfo: ApplicationInfo): AppCategory {
            return when (appInfo.category) {
                ApplicationInfo.CATEGORY_SOCIAL -> AppCategory.SOCIAL
                ApplicationInfo.CATEGORY_GAME -> AppCategory.GAMES
                ApplicationInfo.CATEGORY_VIDEO -> AppCategory.ENTERTAINMENT
                ApplicationInfo.CATEGORY_AUDIO -> AppCategory.ENTERTAINMENT
                ApplicationInfo.CATEGORY_NEWS -> AppCategory.NEWS_READING
                ApplicationInfo.CATEGORY_PRODUCTIVITY -> AppCategory.PRODUCTIVITY
                ApplicationInfo.CATEGORY_IMAGE -> AppCategory.PHOTO_VIDEO
                ApplicationInfo.CATEGORY_MAPS -> AppCategory.UTILITIES
                ApplicationInfo.CATEGORY_ACCESSIBILITY -> AppCategory.UTILITIES
                else -> AppCategory.OTHER
            }
        }
    }
}
