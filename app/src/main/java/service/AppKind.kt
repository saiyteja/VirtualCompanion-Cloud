package com.example.virtualcompanion.service

import android.content.pm.ApplicationInfo
import androidx.annotation.StringRes
import com.example.virtualcompanion.R

/**
 * The ready-made categories, with the times that fit them. Apps that nobody has sorted are found by their name or by what
 * they say of themselves. Chat apps are in none of them, because people need them.
 */
enum class AppKind(
    @StringRes val title: Int, val picture: String, val breakMin: Int, val askMin: Int, private val apps: Set<String>,
    private val androidCategory: Int = ApplicationInfo.CATEGORY_UNDEFINED
) {
    SOCIAL(
        R.string.kind_social, "social", 10, 30, setOf(
            "com.instagram.android", "com.instagram.lite", "com.instagram.barcelona", "com.facebook.katana", "com.facebook.lite",
            "com.snapchat.android", "com.twitter.android", "com.twitter.android.lite", "com.reddit.frontpage", "com.pinterest",
            "com.linkedin.android", "com.tumblr", "xyz.blueskyweb.app", "in.mohalla.sharechat"
        )
    ),
    SHORT_VIDEOS(
        R.string.kind_short, "short", 10, 20, setOf(
            "com.zhiliaoapp.musically", "com.zhiliaoapp.musically.go", "com.ss.android.ugc.trill", "in.mohalla.video",
            "com.eterno.shortvideos", "com.kwai.bulldog", "video.like", "com.roposo.android"
        )
    ),
    VIDEOS(
        R.string.kind_videos, "video", 30, 60, setOf(
            "com.google.android.youtube", "tv.twitch.android.app", "com.dailymotion.dailymotion", "com.vimeo.android.videoapp"
        )
    ),
    GAMES(R.string.kind_games, "games", 20, 45, emptySet(), ApplicationInfo.CATEGORY_GAME),
    SHOPPING(
        R.string.kind_shopping, "shopping", 10, 20, setOf(
            "in.amazon.mShop.android.shopping", "com.amazon.mShop.android.shopping", "com.flipkart.android", "com.myntra.android",
            "com.meesho.supply", "com.ril.ajio", "com.fsn.nykaa", "com.snapdeal.main", "com.ebay.mobile", "com.etsy.android",
            "com.alibaba.aliexpresshd", "com.einnovation.temu", "com.zzkko"
        )
    ),
    NEWS(
        R.string.kind_news, "news", 15, 30, setOf("com.google.android.apps.magazines", "com.eterno", "com.nis.app", "flipboard.app"),
        ApplicationInfo.CATEGORY_NEWS
    ),

    /** Films run in full screen, where the companion is not shown. So there are no times for them. */
    MOVIES(
        R.string.kind_movies, "movies", 30, 60, setOf(
            "com.netflix.mediaclient", "in.startv.hotstar", "com.disney.disneyplus", "com.amazon.avod.thirdpartyclient",
            "com.sonyliv", "com.graymatrix.did", "com.jio.media.ondemand", "com.mxtech.videoplayer.ad",
            "com.mxtech.videoplayer.pro", "com.crunchyroll.crunchyroid", "com.hulu.plus", "com.plexapp.android", "org.videolan.vlc"
        )
    );

    val isQuiet: Boolean
        get() = this == MOVIES

    companion object {
        /** [androidCategory] is the one of [ApplicationInfo]. Null if it is none of these. */
        fun of(app: String, androidCategory: Int): AppKind? = entries.find { app in it.apps }
            ?: entries.find { it.androidCategory != ApplicationInfo.CATEGORY_UNDEFINED && it.androidCategory == androidCategory }
    }
}
