package com.example.virtualcompanion

import android.content.Context
import android.content.Intent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.example.virtualcompanion.service.AppGroup
import com.example.virtualcompanion.service.AppGroups
import com.example.virtualcompanion.service.AppKind

/** An app that the user can open on this phone. */
class PhoneApp(val id: String, val name: String, val icon: ImageBitmap)

object PhoneApps {
    private const val ICON_DP = 40

    private fun launcher() = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

    /** All apps with an entry in the app list, by name. Takes a moment, so not on the main thread. */
    fun all(context: Context): List<PhoneApp> {
        val packages = context.packageManager
        val px = (ICON_DP * context.resources.displayMetrics.density).toInt()
        return packages.queryIntentActivities(launcher(), 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName }
            .map {
                PhoneApp(
                    it.packageName, packages.getApplicationLabel(it).toString(),
                    packages.getApplicationIcon(it).toBitmap(px, px).asImageBitmap()
                )
            }
            .sortedBy { it.name.lowercase() }
    }

    /** The apps of this phone by their category. */
    fun kinds(context: Context): Map<AppKind, List<String>> =
        context.packageManager.queryIntentActivities(launcher(), 0)
            .map { it.activityInfo.applicationInfo }
            .distinctBy { it.packageName }
            .mapNotNull { app -> AppKind.of(app.packageName, app.category)?.let { it to app.packageName } }
            .groupBy({ it.first }, { it.second })

    /** Puts the apps that are not in a group yet into their categories. */
    fun sort(context: Context, groups: List<AppGroup>, kinds: Map<AppKind, List<String>>): List<AppGroup> {
        // the two groups that the first version proposed, if they are still as they were
        val old = setOf(context.getString(R.string.kind_social), context.getString(R.string.kind_videos))
        return AppGroups.sort(groups, kinds, { context.getString(it.title) }) { it.kind == null && it.picture == null && it.name in old && it.hasUsualTimes }
    }
}
