package com.example.virtualcompanion.ui

import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.example.virtualcompanion.R
import com.example.virtualcompanion.service.BatteryTest
import com.example.virtualcompanion.service.CompanionPlace
import com.example.virtualcompanion.service.CompanionSizeChoice
import com.example.virtualcompanion.service.MonkeyBrain
import com.example.virtualcompanion.service.MonkeyToy
import com.example.virtualcompanion.service.PhoneTest
import com.example.virtualcompanion.ui.theme.VirtualCompanionTheme

/** What the test section pretends: null and 0 stand for the real time of day, the real time away and the real battery. */
data class TestChoice(val time: MonkeyBrain.DayTime? = null, val awayMin: Int = 0, val battery: BatteryTest? = null)

/** What the settings page shows. */
data class SettingsState(
    val isRunning: Boolean,
    val sounds: Boolean,
    val dances: Boolean,
    val greets: Boolean,
    val battery: Boolean,
    val toys: Boolean,
    val phone: Boolean,
    /** Null if the user has made a size of their own by pinching. */
    val size: CompanionSizeChoice?,
    val place: CompanionPlace,
    val mayDisplayOverApps: Boolean,
    val hasUsageAccess: Boolean,
    val screenTime: Boolean,
    /** Null in a release: then there is no test section. */
    val test: TestChoice?
)

@Composable
fun SettingsScreen(
    state: SettingsState,
    onRunningChange: (Boolean) -> Unit,
    onSoundsChange: (Boolean) -> Unit,
    onDancesChange: (Boolean) -> Unit,
    onGreetsChange: (Boolean) -> Unit,
    onBatteryChange: (Boolean) -> Unit,
    onToysChange: (Boolean) -> Unit,
    onPhoneChange: (Boolean) -> Unit,
    onSizeChange: (CompanionSizeChoice) -> Unit,
    onPlaceChange: (CompanionPlace) -> Unit,
    onTest: (TestChoice) -> Unit,
    onBatteryTest: (BatteryTest?) -> Unit,
    onToyTest: (MonkeyToy) -> Unit,
    onPhoneTest: (PhoneTest) -> Unit,
    onOpenOverlaySettings: () -> Unit,
    onOpenUsageSettings: () -> Unit,
    onOpenScreenTime: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            // needed for the hole in HomePreview
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        HomePreview(
            state.place, Modifier
                .widthIn(max = MAX_WIDTH)
                .fillMaxWidth()
        )
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier
                .padding(top = 16.dp)
                .semantics { heading() }
        )
        Text(
            text = stringResource(if (state.isRunning) R.string.settings_on else R.string.settings_off),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 24.dp)
        )

        Group {
            SwitchRow(R.string.show_companion, R.string.show_companion_hint, state.isRunning, onRunningChange)
            Line()
            SwitchRow(R.string.greets, R.string.greets_hint, state.greets, onGreetsChange)
            Line()
            SwitchRow(R.string.dances, R.string.dances_hint, state.dances, onDancesChange)
            Line()
            SwitchRow(R.string.battery, R.string.battery_hint, state.battery, onBatteryChange)
            Line()
            SwitchRow(R.string.toys, R.string.toys_hint, state.toys, onToysChange)
            Line()
            SwitchRow(R.string.phone, R.string.phone_hint, state.phone, onPhoneChange)
            Line()
            SwitchRow(R.string.sounds, R.string.sounds_hint, state.sounds, onSoundsChange)
            Line()
            Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 6.dp)) {
                Labels(R.string.size, R.string.size_hint)
                Chips(SIZES, state.size, onSizeChange)
            }
        }

        AnimatedVisibility(!state.mayDisplayOverApps) {
            Column {
                Spacer(Modifier.height(12.dp))
                PermissionCard(
                    R.string.overlay_title, R.string.overlay_text, R.string.overlay_button, onOpenOverlaySettings
                )
            }
        }

        Spacer(Modifier.height(12.dp))
        Group {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onOpenScreenTime)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Labels(R.string.screen_time, R.string.screen_time_hint, Modifier.weight(1f))
                Text(
                    stringResource(if (state.screenTime) R.string.on else R.string.off) + "  ›",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 12.dp)
                )
            }
        }

        if (state.test != null) {
            GroupTitle(R.string.test_title)
            TestSection(state.test, onTest, onBatteryTest, onToyTest, onPhoneTest)
        }

        GroupTitle(R.string.place_title)
        Group(Modifier.selectableGroup()) {
            PlaceRow(CompanionPlace.EVERYWHERE, state.place, onPlaceChange)
            Line()
            PlaceRow(CompanionPlace.HOME_SCREEN, state.place, onPlaceChange)
        }

        AnimatedVisibility(state.place == CompanionPlace.HOME_SCREEN && !state.hasUsageAccess) {
            Column {
                Spacer(Modifier.height(12.dp))
                PermissionCard(R.string.usage_title, R.string.usage_text, R.string.usage_button, onOpenUsageSettings)
            }
        }
        // the companion stands at the bottom; with this room the test section can be moved away from it
        Spacer(Modifier.height(if (state.test != null) 260.dp else 24.dp))
    }
}

internal val MAX_WIDTH = 560.dp

@Composable
internal fun GroupTitle(@StringRes title: Int) = Text(
    text = stringResource(title),
    style = MaterialTheme.typography.titleSmall,
    color = MaterialTheme.colorScheme.onSurfaceVariant,
    modifier = Modifier
        .widthIn(max = MAX_WIDTH)
        .fillMaxWidth()
        .padding(start = 16.dp, top = 28.dp, bottom = 8.dp)
        .semantics { heading() }
)

private val SIZES = listOf(
    CompanionSizeChoice.SMALL to R.string.size_small,
    CompanionSizeChoice.NORMAL to R.string.size_normal,
    CompanionSizeChoice.LARGE to R.string.size_large
)

private val TEST_TIMES = listOf(
    null to R.string.test_real,
    MonkeyBrain.DayTime.MORNING to R.string.test_morning,
    MonkeyBrain.DayTime.DAY to R.string.test_day,
    MonkeyBrain.DayTime.EVENING to R.string.test_evening,
    MonkeyBrain.DayTime.NIGHT to R.string.test_night
)

private val TEST_AWAY = listOf(
    0 to R.string.test_real, 1 to R.string.test_minute, 60 to R.string.test_hour, 300 to R.string.test_hours
)

private val TEST_BATTERY = listOf(
    null to R.string.test_real,
    BatteryTest.PLUGGED_IN to R.string.test_plugged_in,
    BatteryTest.FULL to R.string.test_full,
    BatteryTest.UNPLUGGED to R.string.test_unplugged,
    BatteryTest.LOW to R.string.test_low,
    BatteryTest.VERY_LOW to R.string.test_very_low
)

private val TEST_TOYS = listOf(
    MonkeyToy.BALL to R.string.test_ball, MonkeyToy.BALLOON to R.string.test_balloon, MonkeyToy.BUBBLES to R.string.test_bubbles
)

private val TEST_PHONE = listOf(
    PhoneTest.HEADPHONES_IN to R.string.test_headphones_in, PhoneTest.HEADPHONES_OUT to R.string.test_headphones_out,
    PhoneTest.SHAKE to R.string.test_shake, PhoneTest.SHAKE_HARD to R.string.test_shake_hard,
    PhoneTest.FACE_DOWN to R.string.test_face_down
)

@Composable
private fun TestSection(
    choice: TestChoice, onTest: (TestChoice) -> Unit, onBatteryTest: (BatteryTest?) -> Unit, onToyTest: (MonkeyToy) -> Unit,
    onPhoneTest: (PhoneTest) -> Unit
) = Group {
    Column(Modifier.padding(16.dp)) {
        Labels(R.string.test_time, R.string.test_hint)
        Chips(TEST_TIMES, choice.time) { onTest(choice.copy(time = it)) }
        Labels(R.string.test_away, R.string.test_away_hint, Modifier.padding(top = 12.dp))
        Chips(TEST_AWAY, choice.awayMin) { onTest(choice.copy(awayMin = it)) }
        Labels(R.string.test_battery, R.string.test_battery_hint, Modifier.padding(top = 12.dp))
        Chips(TEST_BATTERY, choice.battery, onBatteryTest)
        Labels(R.string.test_toy, R.string.test_toy_hint, Modifier.padding(top = 12.dp))
        Chips(TEST_TOYS, null, onToyTest)
        Labels(R.string.test_phone, R.string.test_phone_hint, Modifier.padding(top = 12.dp))
        Chips(TEST_PHONE, null, onPhoneTest)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun <T> Chips(all: List<Pair<T, Int>>, chosen: T?, onChoose: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for ((value, label) in all) {
            FilterChip(value == chosen, onClick = { onChoose(value) }, label = { Text(stringResource(label)) })
        }
    }
}

@Composable
internal fun Group(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .widthIn(max = MAX_WIDTH)
            .fillMaxWidth()
    ) {
        Column(modifier, content = content)
    }
}

/** Between two rows of a [Group]. */
@Composable
internal fun Line() = HorizontalDivider(
    Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f)
)

@Composable
internal fun Labels(@StringRes title: Int, @StringRes hint: Int, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            stringResource(title),
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            stringResource(hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

@Composable
internal fun SwitchRow(@StringRes title: Int, @StringRes hint: Int, isOn: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(isOn, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Labels(title, hint, Modifier.weight(1f))
        Switch(checked = isOn, onCheckedChange = null, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
private fun PlaceRow(place: CompanionPlace, chosen: CompanionPlace, onChoose: (CompanionPlace) -> Unit) {
    val isHome = place == CompanionPlace.HOME_SCREEN
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .selectable(place == chosen, role = Role.RadioButton, onClick = { onChoose(place) })
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Labels(
            if (isHome) R.string.place_home else R.string.place_everywhere,
            if (isHome) R.string.place_home_hint else R.string.place_everywhere_hint,
            Modifier.weight(1f)
        )
        RadioButton(selected = place == chosen, onClick = null, modifier = Modifier.padding(start = 12.dp))
    }
}

@Composable
internal fun PermissionCard(@StringRes title: Int, @StringRes text: Int, @StringRes button: Int, onClick: () -> Unit) {
    Group {
        Column(Modifier.padding(16.dp)) {
            Labels(title, text)
            Button(
                onClick = onClick,
                modifier = Modifier
                    .padding(top = 12.dp)
                    .fillMaxWidth()
            ) {
                Text(stringResource(button))
            }
        }
    }
}

@Preview
@Composable
private fun SettingsPreview() = VirtualCompanionTheme {
    SettingsScreen(SettingsState(true, true, true, true, true, true, true, CompanionSizeChoice.NORMAL, CompanionPlace.HOME_SCREEN, true, false, true, TestChoice()), {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {}, {})
}
