package com.example.virtualcompanion

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.annotation.StringRes
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import com.example.virtualcompanion.service.AppGroup
import com.example.virtualcompanion.service.AppGroups

/** An app that the user can open on this phone. */
class PhoneApp(val id: String, val name: String, val icon: ImageBitmap)

object PhoneApps {
    private const val ICON_DP = 40

    /** Apps that are known to take much time. The times of a kind can differ later; for now all have the usual ones. */
    private enum class Kind(@StringRes val title: Int, val apps: List<String>) {
        SOCIAL(
            R.string.group_social, listOf(
                "com.instagram.android", "com.facebook.katana", "com.zhiliaoapp.musically", "com.ss.android.ugc.trill",
                "com.snapchat.android", "com.twitter.android", "com.instagram.barcelona", "com.reddit.frontpage",
                "com.pinterest", "in.mohalla.sharechat", "in.mohalla.video"
            )
        ),
        VIDEO(
            R.string.group_video, listOf(
                "com.google.android.youtube", "com.netflix.mediaclient", "in.startv.hotstar",
                "com.amazon.avod.thirdpartyclient", "tv.twitch.android.app"
            )
        )
    }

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

    /** The first groups: every known kind of which there is an app on this phone. */
    fun suggested(context: Context): List<AppGroup> = Kind.entries.fold(emptyList()) { groups, kind ->
        AppGroups.addTogether(groups, kind.apps.filter { isThere(context, it) }, context.getString(kind.title))
    }

    private fun isThere(context: Context, app: String) = try {
        context.packageManager.getApplicationInfo(app, 0).enabled
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }
}
