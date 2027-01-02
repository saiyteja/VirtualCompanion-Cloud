package com.example.virtualcompanion.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.virtualcompanion.PhoneApp
import com.example.virtualcompanion.R
import com.example.virtualcompanion.service.AppGroup
import com.example.virtualcompanion.service.AppGroups
import com.example.virtualcompanion.service.AppKind
import com.example.virtualcompanion.service.Dashboard
import com.example.virtualcompanion.service.IdeaChoice
import com.example.virtualcompanion.service.ReminderKind

/** What the page "Screen time" shows. */
data class ScreenTimeState(
    val isOn: Boolean,
    val hasUsageAccess: Boolean,
    val isCompanionRunning: Boolean,
    val groups: List<AppGroup>,
    /** All apps of the phone, or null while they are being read. */
    val apps: List<PhoneApp>?,
    /** Null while it is being read. */
    val dashboard: Dashboard?,
    /** Whether a minute lasts a second. Null in a release: then there is no test section. */
    val isFast: Boolean?,
    val ideas: IdeaChoice = IdeaChoice(),
    /** The groups after sorting the apps into the ready-made categories, or null if that is done or not wanted. */
    val sorted: List<AppGroup>? = null
)

private const val NO_PICKER = -1
private const val PICK_NEW = 0

@Composable
fun ScreenTimeScreen(
    state: ScreenTimeState,
    onSwitch: (Boolean) -> Unit,
    onGroups: (List<AppGroup>) -> Unit,
    /** With the sorted groups, or null if the user does not want that. */
    onSort: (List<AppGroup>?) -> Unit,
    onIdeas: (IdeaChoice) -> Unit,
    onOpenUsageSettings: () -> Unit,
    onSwitchOnCompanion: () -> Unit,
    onTest: (ReminderKind) -> Unit,
    onFast: (Boolean) -> Unit,
    onBack: () -> Unit
) {
    /** The group that gets more apps, or one of the two numbers above. */
    var picksFor by rememberSaveable { mutableIntStateOf(NO_PICKER) }
    var opened by rememberSaveable { mutableIntStateOf(NO_PICKER) }
    var showsIdeas by rememberSaveable { mutableStateOf(false) }
    if (showsIdeas) {
        BackHandler { showsIdeas = false }
        IdeasScreen(state.ideas, onIdeas, onBack = { showsIdeas = false })
        return
    }
    if (picksFor != NO_PICKER) {
        BackHandler { picksFor = NO_PICKER }
        AppPicker(
            state, state.groups.find { it.id == picksFor },
            onPicked = { new ->
                // a new group is open at once, to choose its picture and its times
                new.find { group -> group.name != null && state.groups.none { it.id == group.id } }?.let { opened = it.id }
                onGroups(new)
                picksFor = NO_PICKER
            },
            onBack = { picksFor = NO_PICKER }
        )
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Title(R.string.screen_time, onBack)
        if (!state.isOn) {
            Text(
                stringResource(R.string.screen_time_intro),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .widthIn(max = MAX_WIDTH)
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 20.dp)
            )
            Group { SwitchRow(R.string.screen_time_on, R.string.screen_time_on_hint, false, onSwitch) }
        }

        AnimatedVisibility(state.isOn && !state.hasUsageAccess) {
            Column {
                Spacer(Modifier.height(12.dp))
                PermissionCard(R.string.usage_title, R.string.screen_time_usage_text, R.string.usage_button, onOpenUsageSettings)
            }
        }
        AnimatedVisibility(state.isOn && state.hasUsageAccess && !state.isCompanionRunning) {
            Column {
                Spacer(Modifier.height(12.dp))
                PermissionCard(
                    R.string.screen_time_needs_companion, R.string.screen_time_needs_companion_hint,
                    R.string.screen_time_switch_on, onSwitchOnCompanion
                )
                Spacer(Modifier.height(12.dp))
            }
        }

        // everything comes at once, so that nothing moves away while the days are still being read
        AnimatedVisibility(state.isOn && (!state.hasUsageAccess || state.dashboard != null)) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (state.hasUsageAccess && state.dashboard != null && state.dashboard.apps.isNotEmpty()) {
                    DashboardCards(state.dashboard, state.apps.orEmpty())
                }
                GroupTitle(R.string.screen_time_settings)
                Group {
                    SwitchRow(R.string.screen_time_on, R.string.screen_time_on_hint, true, onSwitch)
                    Line()
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(role = Role.Button) { showsIdeas = true }
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        Labels(R.string.ideas, R.string.ideas_hint, Modifier.weight(1f))
                        Text("›", style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                GroupTitle(R.string.screen_time_apps)
                AnimatedVisibility(state.sorted != null) { SortCard(onYes = { onSort(state.sorted) }, onNo = { onSort(null) }) }
                if (state.groups.isEmpty()) Group {
                    Labels(R.string.screen_time_none, R.string.screen_time_none_hint, Modifier.padding(16.dp))
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    for (group in state.groups) GroupCard(
                        state, group, isOpen = opened == group.id,
                        onOpen = { opened = if (it) group.id else NO_PICKER },
                        onChange = { new -> onGroups(state.groups.map { if (it.id == new.id) new else it }) },
                        onGroups = onGroups, onAdd = { picksFor = group.id }
                    )
                }
                Button(
                    onClick = { picksFor = PICK_NEW },
                    modifier = Modifier
                        .padding(top = 16.dp)
                        .widthIn(max = MAX_WIDTH)
                        .fillMaxWidth()
                ) { Text(stringResource(R.string.add_apps)) }

                if (state.isFast != null) {
                    GroupTitle(R.string.test_title)
                    Group {
                        Column(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 6.dp)) {
                            Labels(R.string.test_say, R.string.test_say_hint)
                            Chips(TEST_KINDS, null, onTest)
                        }
                        Line()
                        SwitchRow(R.string.test_fast, R.string.test_fast_hint, state.isFast, onFast)
                    }
                }
            }
        }
        // the companion stands at the bottom; with this room everything can be moved away from it
        Spacer(Modifier.height(260.dp))
    }
}

private val TEST_KINDS = listOf(
    ReminderKind.BREAK to R.string.test_break, ReminderKind.ASK to R.string.test_ask, ReminderKind.PRAISE to R.string.test_praise,
    ReminderKind.OPENED_LESS to R.string.test_opened_less, ReminderKind.OPENED_MORE to R.string.test_opened_more,
    ReminderKind.CLOSED_LESS to R.string.test_closed_less, ReminderKind.WELCOME_TODAY to R.string.test_welcome_today,
    ReminderKind.WELCOME_YESTERDAY to R.string.test_welcome_yesterday, ReminderKind.LEFT_LATE to R.string.test_left_late
)

@Composable
internal fun Title(@StringRes title: Int, onBack: () -> Unit) = Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = Modifier
        .widthIn(max = MAX_WIDTH)
        .fillMaxWidth()
        .padding(bottom = 8.dp)
) {
    val back = stringResource(R.string.back)
    TextButton(onClick = onBack, modifier = Modifier.semantics { contentDescription = back }) {
        Text("‹", style = MaterialTheme.typography.headlineMedium)
    }
    Text(
        stringResource(title),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier.semantics { heading() }
    )
}

/** One group, or one app with its own times. Opened it can be changed. */
@Composable
private fun GroupCard(
    state: ScreenTimeState, group: AppGroup, isOpen: Boolean, onOpen: (Boolean) -> Unit, onChange: (AppGroup) -> Unit,
    onGroups: (List<AppGroup>) -> Unit, onAdd: () -> Unit
) = Group {
    val isGroup = group.name != null
    // apps that are not on the phone any more stay in the group, but there is nothing to see of them
    val apps = state.apps.orEmpty().filter { it.id in group.apps }
    if (isGroup) Row(Modifier.padding(start = 12.dp, end = 16.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Image(rememberPicture("app_kinds/${group.look}.webp"), contentDescription = null, modifier = Modifier.size(44.dp))
        Text(
            group.name.orEmpty(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(start = 10.dp)
        )
    }
    for (app in apps) AppRow(app, null) {
        if (isOpen) {
            if (isGroup && group.apps.size > 1) TextButton(onClick = { onGroups(AppGroups.single(state.groups, app.id)) }) {
                Text(stringResource(R.string.own_timer))
            }
            val remove = stringResource(R.string.remove_app, app.name)
            TextButton(
                onClick = { onGroups(AppGroups.remove(state.groups, app.id)) },
                modifier = Modifier.semantics { contentDescription = remove }
            ) { Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error) }
        }
    }
    Line()
    AnimatedVisibility(isOpen) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (isGroup && group.kind == null) NameAndPicture(group, onChange)
            if (!group.isQuiet) {
                Minutes(R.string.break_after, R.string.break_after_hint, group.breakMin) { onChange(group.copy(breakMin = it)) }
                Minutes(R.string.ask_after, R.string.ask_after_hint, group.askMin) { onChange(group.copy(askMin = it)) }
                if (!group.hasUsualTimes) TextButton(onClick = { onChange(group.withUsualTimes()) }) { Text(stringResource(R.string.usual_times)) }
            }
            if (isGroup) {
                OutlinedButton(onClick = onAdd, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.add_to_group)) }
                TextButton(onClick = { onGroups(AppGroups.removeGroup(state.groups, group.id)) }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.remove_group), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, end = 4.dp)) {
        Column(Modifier.weight(1f)) {
            if (group.isQuiet) Hint(stringResource(R.string.times_quiet))
            else if (!isOpen) Hint(stringResource(if (isGroup) R.string.times_each else R.string.times, group.breakMin, group.askMin))
        }
        TextButton(onClick = { onOpen(!isOpen) }) { Text(stringResource(if (isOpen) R.string.done else R.string.change)) }
    }
}

/** Proposes the ready-made categories to who has used the page before there were any. */
@Composable
private fun SortCard(onYes: () -> Unit, onNo: () -> Unit) = Column {
    Group {
        Column(Modifier.padding(16.dp)) {
            Row(Modifier.padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (kind in listOf(AppKind.SOCIAL, AppKind.VIDEOS, AppKind.GAMES, AppKind.SHOPPING, AppKind.NEWS)) {
                    Image(rememberPicture("app_kinds/${kind.picture}.webp"), contentDescription = null, modifier = Modifier.size(40.dp))
                }
            }
            Labels(R.string.sort_title, R.string.sort_hint)
            Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = onYes, modifier = Modifier.weight(1f)) { Text(stringResource(R.string.sort_yes)) }
                TextButton(onClick = onNo) { Text(stringResource(R.string.sort_no)) }
            }
        }
    }
    Spacer(Modifier.height(12.dp))
}

/** The pictures for own groups. */
private val PICTURES = listOf("sport", "music", "book", "love", "games", "video", "social", "shopping", "news", "movies")

private val AppGroup.look: String
    get() = picture ?: kind?.picture ?: PICTURES[3]

@Composable
private fun NameAndPicture(group: AppGroup, onChange: (AppGroup) -> Unit) {
    var name by rememberSaveable(group.id) { mutableStateOf(group.name.orEmpty()) }
    OutlinedTextField(
        name, {
            name = it
            // a group without a name would count as a single app
            if (it.isNotBlank()) onChange(group.copy(name = it.trim()))
        }, singleLine = true, label = { Text(stringResource(R.string.group_name)) }, modifier = Modifier.fillMaxWidth()
    )
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        PICTURES.forEachIndexed { i, picture ->
            val isChosen = picture == group.look
            val words = stringResource(R.string.picture, i + 1)
            Image(
                rememberPicture("app_kinds/$picture.webp"), contentDescription = words,
                modifier = Modifier
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (isChosen) MaterialTheme.colorScheme.primary.copy(alpha = 0.22f) else Color.Transparent)
                    .selectable(isChosen, role = Role.RadioButton) { onChange(group.copy(picture = picture)) }
                    .padding(6.dp)
                    .size(44.dp)
            )
        }
    }
}

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun AppRow(app: PhoneApp, hint: String?, modifier: Modifier = Modifier, end: @Composable () -> Unit) = Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
        .fillMaxWidth()
        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
) {
    Image(app.icon, contentDescription = null, modifier = Modifier.size(36.dp))
    Column(
        Modifier
            .weight(1f)
            .padding(start = 12.dp)
    ) {
        Text(
            app.name, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1, overflow = TextOverflow.Ellipsis
        )
        if (hint != null) Hint(hint)
    }
    end()
}

/** A number of minutes that can be made smaller and larger in steps. */
@Composable
private fun Minutes(@StringRes title: Int, @StringRes hint: Int, minutes: Int, onChange: (Int) -> Unit) = Row(
    verticalAlignment = Alignment.CenterVertically
) {
    Labels(title, hint, Modifier.weight(1f))
    Step("−", R.string.less, minutes > AppGroup.STEP_MIN) { onChange(minutes - AppGroup.STEP_MIN) }
    Text(
        stringResource(R.string.minutes_short, minutes),
        style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(horizontal = 10.dp)
    )
    Step("+", R.string.more, minutes < AppGroup.MOST_MIN) { onChange(minutes + AppGroup.STEP_MIN) }
}

@Composable
private fun Step(sign: String, @StringRes name: Int, isEnabled: Boolean, onClick: () -> Unit) {
    val text = stringResource(name)
    FilledTonalIconButton(onClick = onClick, enabled = isEnabled, modifier = Modifier.semantics { contentDescription = text }) {
        Text(sign, style = MaterialTheme.typography.titleLarge)
    }
}

/** The list of all apps of the phone, to add some to [group], or as new ones if it is null. */
@Composable
private fun AppPicker(
    state: ScreenTimeState, group: AppGroup?, onPicked: (List<AppGroup>) -> Unit, onBack: () -> Unit
) {
    var search by rememberSaveable { mutableStateOf("") }
    var picked by rememberSaveable { mutableStateOf(emptyList<String>()) }
    val defaultName = stringResource(R.string.group_default)
    var name by rememberSaveable { mutableStateOf("") }
    val taken = remember(state.groups, group) { (group?.let(::listOf) ?: state.groups).flatMap { it.apps }.toSet() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Title(R.string.add_apps, onBack)
        OutlinedTextField(
            search, { search = it }, singleLine = true, label = { Text(stringResource(R.string.search)) },
            modifier = Modifier
                .widthIn(max = MAX_WIDTH)
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        )
        if (state.apps == null) CircularProgressIndicator(Modifier.padding(32.dp))
        LazyColumn(
            Modifier
                .weight(1f)
                .widthIn(max = MAX_WIDTH)
        ) {
            items(state.apps.orEmpty().filter { it.name.contains(search.trim(), ignoreCase = true) }, key = { it.id }) { app ->
                val isTaken = app.id in taken
                val isPicked = app.id in picked
                AppRow(
                    app, if (isTaken) stringResource(R.string.already_in) else null,
                    Modifier.toggleable(isPicked || isTaken, enabled = !isTaken, role = Role.Checkbox) {
                        picked = if (it) picked + app.id else picked - app.id
                    }
                ) { Checkbox(checked = isPicked || isTaken, onCheckedChange = null, enabled = !isTaken, modifier = Modifier.padding(12.dp)) }
            }
        }
        AnimatedVisibility(picked.isNotEmpty()) {
            Buttons {
                if (group != null) Button(
                    onClick = { onPicked(AppGroups.addTo(state.groups, group.id, picked)) }, modifier = Modifier.fillMaxWidth()
                ) { Text(stringResource(R.string.add_these)) }
                else {
                    if (picked.size > 1) {
                        OutlinedTextField(
                            name, { name = it }, singleLine = true, label = { Text(stringResource(R.string.group_name)) },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = { onPicked(AppGroups.addTogether(state.groups, picked, name.trim().ifEmpty { defaultName })) },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text(stringResource(R.string.add_together)) }
                    }
                    OutlinedButton(
                        onClick = { onPicked(AppGroups.addEach(state.groups, picked)) }, modifier = Modifier.fillMaxWidth()
                    ) { Text(stringResource(if (picked.size > 1) R.string.add_each else R.string.add_apps)) }
                }
            }
        }
    }
}

@Composable
private fun Buttons(content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier
        .widthIn(max = MAX_WIDTH)
        .fillMaxWidth()
        .padding(top = 12.dp),
    verticalArrangement = Arrangement.spacedBy(6.dp), content = content
)
