package com.example.virtualcompanion.ui

import android.app.WallpaperManager
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.example.virtualcompanion.R
import com.example.virtualcompanion.service.CompanionPlace
import com.example.virtualcompanion.ui.theme.SkyBottom
import com.example.virtualcompanion.ui.theme.SkyTop

private val CORNER = 28.dp
private val ICON = 38.dp

/**
 * A small picture of the user's phone: the companion on the home screen, or in front of an app. Behind it is the real
 * wallpaper. The app never reads that picture, which would need a permission: the page only has a hole here, and
 * Android draws the wallpaper behind the page.
 */
@Composable
fun HomePreview(place: CompanionPlace, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val isDrawnByStudio = LocalInspectionMode.current
    val hasWallpaper = remember {
        !isDrawnByStudio && WallpaperManager.getInstance(context).isWallpaperSupported
    }
    val shape = RoundedCornerShape(CORNER)
    Box(
        modifier
            .height(232.dp)
            .drawBehind {
                val radius = CornerRadius(CORNER.toPx())
                if (hasWallpaper) {
                    drawRoundRect(Color.Black, cornerRadius = radius, blendMode = BlendMode.Clear)
                } else {
                    drawRoundRect(Brush.verticalGradient(listOf(SkyTop, SkyBottom)), cornerRadius = radius)
                }
            }
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f), shape)
            .clip(shape)
    ) {
        Crossfade(place, label = "place") {
            if (it == CompanionPlace.HOME_SCREEN) AppIcons() else OpenApp()
        }
        Image(
            painter = painterResource(R.drawable.companion_hello),
            contentDescription = null,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 8.dp)
                .height(150.dp)
        )
    }
}

/** Two rows of icons, as on a home screen. */
@Composable
private fun AppIcons() = Column(
    verticalArrangement = Arrangement.spacedBy(20.dp),
    modifier = Modifier
        .fillMaxSize()
        .padding(horizontal = 24.dp, vertical = 22.dp)
) {
    repeat(2) {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            repeat(4) {
                Box(
                    Modifier
                        .size(ICON)
                        .background(Color.White.copy(alpha = 0.55f), RoundedCornerShape(11.dp))
                        .border(1.dp, Color.Black.copy(alpha = 0.06f), RoundedCornerShape(11.dp))
                )
            }
        }
    }
}

/** An app that covers the home screen. */
@Composable
private fun OpenApp() {
    val line = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
    Column(
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .padding(start = 20.dp, top = 20.dp, end = 20.dp)
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp))
            .padding(18.dp)
    ) {
        for (width in listOf(0.45f, 1f, 0.9f, 0.96f, 0.6f, 1f, 0.85f)) {
            Box(
                Modifier
                    .fillMaxWidth(width)
                    .height(10.dp)
                    .background(line, RoundedCornerShape(5.dp))
            )
        }
    }
}
