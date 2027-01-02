package com.example.virtualcompanion.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.virtualcompanion.R
import com.example.virtualcompanion.service.IdeaChoice
import com.example.virtualcompanion.service.MonkeyBrain.DayTime
import com.example.virtualcompanion.service.OwnIdea
import com.example.virtualcompanion.service.ScreenTimeIdea
import com.example.virtualcompanion.service.SpeechLook

private val DayTime.title: Int
    @StringRes get() = when (this) {
        DayTime.MORNING -> R.string.time_morning
        DayTime.DAY -> R.string.time_day
        DayTime.EVENING -> R.string.time_evening
        DayTime.NIGHT -> R.string.time_night
    }

/** What the monkey may suggest: its own ideas can be switched off, and the user can add more. */
@Composable
internal fun IdeasScreen(choice: IdeaChoice, onChange: (IdeaChoice) -> Unit, onBack: () -> Unit) = Column(
    modifier = Modifier
        .fillMaxSize()
        .background(MaterialTheme.colorScheme.background)
        .verticalScroll(rememberScrollState())
        .safeDrawingPadding()
        .padding(horizontal = 20.dp, vertical = 8.dp),
    horizontalAlignment = Alignment.CenterHorizontally
) {
    Title(R.string.ideas, onBack)
    Group {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Labels(R.string.ideas_own, R.string.ideas_own_hint)
            NewIdea { onChange(choice.copy(own = choice.own.filter { old -> old.text != it.text } + it)) }
        }
        for (idea in choice.own) {
            Line()
            IdeaRow(SpeechLook.IDEA, idea.text, idea.times) {
                val words = stringResource(R.string.idea_remove, idea.text)
                TextButton(onClick = { onChange(choice.copy(own = choice.own - idea)) }, Modifier.semantics { contentDescription = words }) {
                    Text(stringResource(R.string.remove), color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    GroupTitle(R.string.ideas_ready)
    Group {
        ScreenTimeIdea.entries.forEachIndexed { i, idea ->
            if (i > 0) Line()
            val isOn = idea !in choice.off
            IdeaRow(
                idea.look, stringResource(idea.text), idea.times.toSet(),
                Modifier.toggleable(isOn, role = Role.Switch) { onChange(choice.copy(off = if (it) choice.off - idea else choice.off + idea)) }
            ) { Switch(checked = isOn, onCheckedChange = null, modifier = Modifier.padding(start = 8.dp, end = 8.dp)) }
        }
    }
    // the companion stands at the bottom; with this room everything can be moved away from it
    Spacer(Modifier.height(260.dp))
}

@Composable
private fun IdeaRow(look: SpeechLook, text: String, times: Set<DayTime>, modifier: Modifier = Modifier, end: @Composable () -> Unit) = Row(
    verticalAlignment = Alignment.CenterVertically,
    modifier = modifier
        .fillMaxWidth()
        .padding(start = 12.dp, end = 8.dp, top = 10.dp, bottom = 10.dp)
) {
    Image(rememberPicture("screen_time/${look.picture}.webp"), contentDescription = null, modifier = Modifier.size(44.dp))
    Column(
        Modifier
            .weight(1f)
            .padding(start = 12.dp)
    ) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface)
        Text(
            if (times.size == DayTime.entries.size) stringResource(R.string.idea_all_day)
            else times.sorted().map { stringResource(it.title) }.joinToString(" · "),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    end()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewIdea(onAdd: (OwnIdea) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    // most ideas fit whenever the user is awake
    val usual = listOf(DayTime.MORNING, DayTime.DAY, DayTime.EVENING)
    var times by rememberSaveable { mutableStateOf(usual) }
    val focus = LocalFocusManager.current
    OutlinedTextField(
        text, { text = it.take(OwnIdea.MOST_LETTERS) }, singleLine = true, label = { Text(stringResource(R.string.idea_text)) },
        modifier = Modifier.fillMaxWidth()
    )
    Text(
        stringResource(R.string.idea_when), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        for (time in DayTime.entries) FilterChip(
            selected = time in times, onClick = { times = if (time in times) times - time else times + time },
            label = { Text(stringResource(time.title)) }
        )
    }
    Button(
        onClick = {
            onAdd(OwnIdea(text.trim(), times.toSet()))
            text = ""
            times = usual
            focus.clearFocus()
        },
        enabled = text.isNotBlank() && times.isNotEmpty(), modifier = Modifier.fillMaxWidth()
    ) { Text(stringResource(R.string.idea_add)) }
}
