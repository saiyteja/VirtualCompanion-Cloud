package com.example.virtualcompanion.ui

import android.graphics.BitmapFactory
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.virtualcompanion.PhoneApp
import com.example.virtualcompanion.R
import com.example.virtualcompanion.service.AppUse
import com.example.virtualcompanion.service.Dashboard
import com.example.virtualcompanion.service.DayMood
import com.example.virtualcompanion.service.DayUse
import com.example.virtualcompanion.service.SpeechLook
import com.example.virtualcompanion.service.minutesText
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

private val GAP = 12.dp
private val BARS = 128.dp

/** The colours that are not those of a card: [main] for what counts, [soft] for the other days, [track] below a bar. */
private class DashColors(val main: Color, val soft: Color, val track: Color, val extra: Color, val extraTrack: Color)

private val LIGHT = DashColors(Color(0xFF3B55E0), Color(0xFFB4C1FA), Color(0xFFDBE2FF), Color(0xFFE2682C), Color(0xFFFBD9C6))
private val DARK = DashColors(Color(0xFF8C9DFF), Color(0xFF414C86), Color(0xFF2C335A), Color(0xFFFF9160), Color(0xFF5A3524))

private val colors: DashColors
    @Composable get() = if (isSystemInDarkTheme()) DARK else LIGHT

/** Goes a little too far and comes back, like the cards of the monkey. */
private val SPRINGY = CubicBezierEasing(0.2f, 1.35f, 0.4f, 1f)

/** False only for the first moment, so that everything can grow when the page opens. */
private val LocalIsGrown = compositionLocalOf { true }

/** Comes from 0 when the page opens, [after] so many milliseconds, and later follows [value]. */
@Composable
private fun grown(value: Float, after: Int, millis: Int = 750): State<Float> = animateFloatAsState(
    if (LocalIsGrown.current) value else 0f, tween(millis, after, SPRINGY), label = "grow"
)

@Composable
internal fun rememberPicture(file: String): ImageBitmap {
    val context = LocalContext.current
    return remember(file) { context.assets.open(file).use { BitmapFactory.decodeStream(it) }.asImageBitmap() }
}

/** The use of today and of the last days. [phoneApps] knows the names and icons. */
@Composable
internal fun DashboardCards(dashboard: Dashboard, phoneApps: List<PhoneApp>) {
    var isGrown by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { isGrown = true }
    val byId = remember(phoneApps) { phoneApps.associateBy { it.id } }
    CompositionLocalProvider(LocalIsGrown provides isGrown) {
        Column(
            Modifier
                .widthIn(max = MAX_WIDTH)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(GAP)
        ) {
            TodayCard(dashboard)
            MoodLine(dashboard.mood)
            WeekCard(dashboard.week, byId)
            AppsCard(dashboard.apps, byId)
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(GAP)) {
                Moment(dashboard.closed, R.plurals.dash_closed, SpeechLook.PROUD, 4)
                Moment(dashboard.added, R.plurals.dash_added, SpeechLook.MORE_TIME, 5)
            }
            if (dashboard.scrollApps.isNotEmpty()) ScrollCard(dashboard, byId)
        }
    }
}

/** A card that comes in from below, one after the other by its [place]. */
@Composable
private fun DashCard(
    place: Int, modifier: Modifier = Modifier, look: SpeechLook? = null, padding: Dp = 16.dp, content: @Composable BoxScope.() -> Unit
) {
    val shown by grown(1f, place * 70, 600)
    val dark = isSystemInDarkTheme()
    val shape = RoundedCornerShape(28.dp)
    val back = if (look == null) Modifier.background(MaterialTheme.colorScheme.surface, shape)
    else Modifier.background(Brush.linearGradient(listOf(Color(look.top(dark)), Color(look.bottom(dark)))), shape)
    Box(
        modifier
            .graphicsLayer {
                alpha = (shown * 1.4f).coerceIn(0f, 1f)
                translationY = (1f - shown) * 36.dp.toPx()
            }
            .then(back)
            .fillMaxWidth()
            .padding(padding), content = content
    )
}

@Composable
private fun Head(text: String, modifier: Modifier = Modifier) = Text(
    text, style = MaterialTheme.typography.titleMedium, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = ink,
    modifier = modifier.semantics { heading() }
)

@Composable
private fun Small(text: String, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.bodySmall, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = modifier)

private val ink: Color
    @Composable get() = if (isSystemInDarkTheme()) Color.White else Color(0xFF1B2140)

// ------------------------------------------------------------ today

@Composable
private fun TodayCard(dashboard: Dashboard) = DashCard(0, look = SpeechLook.TIME_OVER) {
    val context = LocalContext.current
    val of = stringResource(R.string.dash_of, minutesText(context, dashboard.limit))
    val words = stringResource(R.string.dash_day, stringResource(R.string.dash_today), minutesText(context, dashboard.minutes)) + " " + of
    Row(verticalAlignment = Alignment.Bottom) {
        Column(
            Modifier
                .weight(1f)
                .clearAndSetSemantics { contentDescription = words }) {
            Head(stringResource(R.string.dash_today))
            Ring(dashboard.minutes, dashboard.limit, Modifier.padding(top = 10.dp, bottom = 10.dp))
            Text(of, style = MaterialTheme.typography.bodyMedium, color = ink)
        }
        Monkey(dashboard.mood, Modifier.padding(end = 6.dp))
    }
}

@Composable
private fun Ring(minutes: Int, limit: Int, modifier: Modifier) {
    val part by grown(if (limit == 0) 0f else minutes.toFloat() / limit, 180, 1100)
    val count by animateFloatAsState(if (LocalIsGrown.current) minutes.toFloat() else 0f, tween(1000, 180), label = "count")
    val isOver = minutes > limit
    val front = if (isOver) colors.extra else colors.main
    val back = if (isSystemInDarkTheme()) Color(0x33FFFFFF) else Color(0xFFCBD6FF)
    Box(modifier.size(156.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val w = 16.dp.toPx()
            val at = Offset(w / 2, w / 2)
            val size = Size(size.width - w, size.height - w)
            drawArc(back, 0f, 360f, false, at, size, style = Stroke(w))
            if (part > 0.001f) drawArc(front, -90f, 360f * part.coerceAtMost(1f), false, at, size, style = Stroke(w, cap = StrokeCap.Round))
        }
        val now = count.roundToInt()
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (now < 60) "$now" else clock(now), fontSize = 42.sp, lineHeight = 44.sp,
                fontWeight = FontWeight.SemiBold, color = ink
            )
            Text(stringResource(if (now < 60) R.string.dash_minutes else R.string.dash_hours), style = MaterialTheme.typography.bodyMedium, color = ink.copy(alpha = 0.72f))
        }
    }
}

private val DayMood.picture: String
    get() = "monkey_moods/${name.lowercase(Locale.ROOT)}.webp"

private val DayMood.text: Int
    @StringRes get() = when (this) {
        DayMood.FRESH -> R.string.dash_fresh
        DayMood.CALM -> R.string.dash_calm
        DayMood.BUSY -> R.string.dash_busy
        DayMood.PROUD -> R.string.dash_proud
        DayMood.WORRIED -> R.string.dash_worried
    }

private val DayMood.look: SpeechLook
    get() = when (this) {
        DayMood.FRESH -> SpeechLook.WATER
        DayMood.CALM -> SpeechLook.PLANT
        DayMood.BUSY -> SpeechLook.TEA
        DayMood.PROUD -> SpeechLook.PROUD
        DayMood.WORRIED -> SpeechLook.WALK
    }

@Composable
private fun Monkey(mood: DayMood, modifier: Modifier) {
    val isGrown = LocalIsGrown.current
    val size by animateFloatAsState(if (isGrown) 1f else 0.3f, spring(0.45f, Spring.StiffnessMediumLow), label = "monkey")
    val breath by rememberInfiniteTransition(label = "breath").animateFloat(
        0f, 1f, infiniteRepeatable(tween(1900), RepeatMode.Reverse), label = "breath"
    )
    Image(
        rememberPicture(mood.picture), contentDescription = null,
        modifier = modifier
            .size(122.dp, 188.dp)
            .graphicsLayer {
                transformOrigin = TransformOrigin(0.5f, 0.95f)
                scaleX = size * (1f - 0.010f * breath)
                scaleY = size * (1f + 0.018f * breath)
            }
    )
}

@Composable
private fun MoodLine(mood: DayMood) = DashCard(1, look = mood.look, padding = 14.dp) {
    AnimatedContent(mood, label = "mood") {
        Text(stringResource(it.text), fontSize = 16.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.SemiBold, color = ink, modifier = Modifier.padding(start = 2.dp))
    }
}

// ------------------------------------------------------------ the week

private fun dayName(date: LocalDate, style: TextStyle): String =
    date.dayOfWeek.getDisplayName(style, Locale.getDefault()).replaceFirstChar { it.uppercase() }

@Composable
private fun WeekCard(week: List<DayUse>, apps: Map<String, PhoneApp>) = DashCard(2) {
    val today = week.last().date
    // kept as the days before today, so that it stays right after midnight
    var chosen by rememberSaveable { mutableStateOf<Long?>(null) }
    val open = week.find { it.date.toEpochDay() == chosen }
    val most = max(30, week.maxOf { it.minutes ?: 0 })
    Column {
        Head(stringResource(R.string.dash_week))
        Small(stringResource(R.string.dash_week_hint))
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 8.dp), horizontalArrangement = Arrangement.SpaceBetween
        ) {
            week.forEachIndexed { i, day ->
                val isChosen = day == (open ?: week.last())
                DayBar(i, day, most, day.date == today, isChosen) {
                    chosen = if (open == day) null else day.date.toEpochDay()
                }
            }
        }
        // the last day that was open stays there while it closes
        var shown by remember { mutableStateOf(open) }
        if (open != null) shown = open
        AnimatedVisibility(open != null) { shown?.let { DayApps(it, it.date == today, apps) } }
    }
}

@Composable
private fun RowScope.DayBar(place: Int, day: DayUse, most: Int, isToday: Boolean, isChosen: Boolean, onClick: () -> Unit) {
    val height by grown((day.minutes ?: 0).toFloat() / most, 260 + place * 60)
    val color by animateColorAsState(if (isChosen) colors.main else colors.soft, label = "bar")
    val name = if (isToday) stringResource(R.string.dash_today) else dayName(day.date, TextStyle.SHORT)
    val time = day.minutes?.let { minutesText(LocalContext.current, it) } ?: stringResource(R.string.dash_unknown)
    // seven names have to fit next to each other, also with large letters
    val small = with(LocalDensity.current) { (12.5f * fontScale.coerceAtMost(1.12f)).dp.toSp() }
    val words = stringResource(R.string.dash_day, if (isToday) name else dayName(day.date, TextStyle.FULL), time)
    Column(
        Modifier
            .weight(1f)
            .selectable(isChosen, remember { MutableInteractionSource() }, null, day.minutes != null, Role.Button, onClick)
            .clearAndSetSemantics { contentDescription = words },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .height(BARS + 24.dp)
                .fillMaxWidth(), contentAlignment = Alignment.BottomCenter
        ) {
            if (day.minutes == null) Text("–", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else {
                // a day without any use still has a place
                val bar = (BARS * height).coerceIn(3.dp, BARS + 6.dp)
                Box(
                    Modifier
                        .size(24.dp, bar)
                        .background(color, RoundedCornerShape(topStart = 8.dp, topEnd = 8.dp))
                )
                if (isChosen) Text(
                    barTime(day.minutes), fontSize = small, lineHeight = small, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1,
                    softWrap = false, overflow = TextOverflow.Visible, modifier = Modifier.offset(y = -bar - 5.dp)
                )
            }
        }
        Text(
            name, fontSize = small, lineHeight = small * 1.3f, maxLines = 1, softWrap = false, textAlign = TextAlign.Center,
            fontWeight = if (isChosen) FontWeight.SemiBold else FontWeight.Medium,
            color = if (isChosen) ink else MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp)
        )
    }
}

private fun clock(minutes: Int) = "%d:%02d".format(minutes / 60, minutes % 60)

/** Short enough to stand above a bar. */
@Composable
private fun barTime(minutes: Int) = if (minutes < 60) shortTime(minutes) else clock(minutes) + " h"

@Composable
private fun shortTime(minutes: Int) = if (minutes < 60) stringResource(R.string.minutes_short, minutes) else minutesText(LocalContext.current, minutes)

@Composable
private fun DayApps(day: DayUse, isToday: Boolean, apps: Map<String, PhoneApp>) = Column(
    Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(9.dp)
) {
    Box(
        Modifier
            .fillMaxWidth()
            .height(1.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f))
    )
    val name = if (isToday) stringResource(R.string.dash_today) else dayName(day.date, TextStyle.FULL)
    Text(
        stringResource(R.string.dash_day, name, minutesText(LocalContext.current, day.minutes ?: 0)), fontSize = 16.sp,
        fontWeight = FontWeight.SemiBold, color = ink
    )
    val most = day.apps.maxOfOrNull { it.second } ?: 1
    for ((id, minutes) in day.apps) {
        val app = apps[id] ?: continue
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(app.icon, contentDescription = null, modifier = Modifier.size(26.dp))
            Text(
                app.name, fontSize = 14.sp, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .padding(horizontal = 10.dp)
                    .width(82.dp)
            )
            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .weight(max(0.02f, 0.68f * minutes / most))
                        .height(10.dp)
                        .background(colors.main, RoundedCornerShape(topEnd = 5.dp, bottomEnd = 5.dp))
                )
                Text(
                    shortTime(minutes), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1, softWrap = false,
                    modifier = Modifier
                        .weight(1f - max(0.02f, 0.68f * minutes / most))
                        .padding(start = 8.dp)
                )
            }
        }
    }
}

// ------------------------------------------------------------ the apps

@Composable
private fun AppsCard(uses: List<AppUse>, apps: Map<String, PhoneApp>) = DashCard(3) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Head(stringResource(R.string.dash_apps))
        uses.forEachIndexed { i, use -> apps[use.app]?.let { AppBar(i, use, it) } }
    }
}

@Composable
private fun AppBar(place: Int, use: AppUse, app: PhoneApp) = Row(
    verticalAlignment = Alignment.CenterVertically, modifier = Modifier.semantics(mergeDescendants = true) {}
) {
    val isExtra = use.minutes > use.limit
    val part by grown((use.minutes.toFloat() / use.limit).coerceAtMost(1f), 320 + place.coerceAtMost(8) * 70)
    val front = if (isExtra) colors.extra else colors.main
    val back = if (isExtra) colors.extraTrack else colors.track
    Image(app.icon, contentDescription = null, modifier = Modifier.size(40.dp))
    Column(
        Modifier
            .weight(1f)
            .padding(start = 12.dp)
    ) {
        Row {
            Text(
                app.name, fontSize = 15.5.sp, lineHeight = 20.sp, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
            )
            val used = stringResource(R.string.dash_used, use.minutes)
            val of = stringResource(R.string.dash_used_of, use.limit)
            Text(buildAnnotatedString {
                withStyle(SpanStyle(ink, fontWeight = FontWeight.SemiBold)) { append(used) }
                append(of)
            }, fontSize = 15.sp, lineHeight = 20.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(start = 8.dp))
        }
        Canvas(
            Modifier
                .padding(vertical = 5.dp)
                .fillMaxWidth()
                .height(10.dp)
        ) {
            val round = CornerRadius(size.height / 2)
            drawRoundRect(back, cornerRadius = round)
            val w = size.width * part.coerceIn(0f, 1f)
            if (w > 0.5f) drawRoundRect(front, size = Size(max(w, size.height), size.height), cornerRadius = round)
        }
        val left = use.limit - use.minutes
        Small(
            if (left == 0) stringResource(R.string.dash_over)
            else stringResource(if (left > 0) R.string.dash_left else R.string.dash_extra, shortTime(abs(left)))
        )
    }
}

// ------------------------------------------------------------ good moments and doomscrolling

@Composable
private fun RowScope.Moment(count: Int, @PluralsRes text: Int, look: SpeechLook, place: Int) = DashCard(
    place, Modifier
        .weight(1f)
        .fillMaxHeight(), look
) {
    val size by grown(1f, 500 + place * 70)
    Column(Modifier.semantics(mergeDescendants = true) {}) {
        Text("$count", fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.SemiBold, color = ink)
        Text(pluralStringResource(text, count), fontSize = 13.5.sp, lineHeight = 17.sp, color = ink, modifier = Modifier.padding(top = 2.dp))
    }
    Image(
        rememberPicture("screen_time/${look.picture}.webp"), contentDescription = null,
        modifier = Modifier
            .align(Alignment.TopEnd)
            .offset(8.dp, (-26).dp)
            .size(62.dp)
            .graphicsLayer {
                scaleX = size
                scaleY = size
                rotationZ = (1f - size) * -32f
            }
    )
}

@Composable
private fun ScrollCard(dashboard: Dashboard, apps: Map<String, PhoneApp>) = DashCard(6, look = SpeechLook.EYES) {
    val known = dashboard.scrollApps.mapNotNull { apps[it] }
    if (known.isEmpty()) return@DashCard
    Column {
        Text(stringResource(R.string.dash_scroll), fontSize = 15.sp, color = ink)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                shortTime(dashboard.scrollMinutes), fontSize = 32.sp, lineHeight = 38.sp, fontWeight = FontWeight.SemiBold, color = ink,
                modifier = Modifier.weight(1f)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (app in known.take(4)) Image(app.icon, contentDescription = null, modifier = Modifier.size(30.dp))
            }
        }
        val names = known.map { it.name }
        Text(
            if (names.size == 1) stringResource(R.string.dash_scroll_note_one, names[0])
            else {
                val first = if (names.size > 3) names.take(3) else names.dropLast(1)
                stringResource(R.string.dash_scroll_note, first.joinToString(", "), if (names.size > 3) stringResource(R.string.dash_scroll_similar) else names.last())
            },
            fontSize = 12.sp, lineHeight = 16.sp, color = ink.copy(alpha = 0.66f), modifier = Modifier.padding(top = 4.dp)
        )
    }
}
