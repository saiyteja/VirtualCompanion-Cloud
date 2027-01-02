package com.example.virtualcompanion

import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.virtualcompanion.service.AppGroup
import com.example.virtualcompanion.service.AppKind
import com.example.virtualcompanion.service.CompanionService
import com.example.virtualcompanion.service.Dashboard
import com.example.virtualcompanion.service.IdeaChoice
import com.example.virtualcompanion.service.ScreenDay
import com.example.virtualcompanion.service.ScreenTimeDays
import com.example.virtualcompanion.service.ScreenTimeSettings
import com.example.virtualcompanion.service.UsageAccess
import com.example.virtualcompanion.ui.ScreenTimeScreen
import com.example.virtualcompanion.ui.ScreenTimeState
import com.example.virtualcompanion.ui.theme.RoundTypography
import com.example.virtualcompanion.ui.theme.VirtualCompanionTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate

/** The page "Screen time": which apps, in which groups, and after how long the companion says something. */
class ScreenTimeActivity : ComponentActivity() {
    private companion object {
        const val REFRESH_MS = 15_000L
    }

    private val settings by lazy { ScreenTimeSettings(this) }
    private var isOn by mutableStateOf(false)
    private var hasUsageAccess by mutableStateOf(false)
    private var groups by mutableStateOf(emptyList<AppGroup>())
    private var apps by mutableStateOf<List<PhoneApp>?>(null)
    private var days by mutableStateOf(emptyMap<LocalDate, ScreenDay>())
    private var today by mutableStateOf<ScreenDay?>(null)
    private var isFast by mutableStateOf(false)
    private var ideas by mutableStateOf(IdeaChoice())
    private var kinds by mutableStateOf<Map<AppKind, List<String>>?>(null)
    private var isSorted by mutableStateOf(true)
    private var readOn: LocalDate? = null
    private var readFor = emptySet<String>()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        groups = settings.groups.orEmpty()
        ideas = settings.ideas
        isSorted = settings.isSorted
        val hasTests = applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0
        setContent {
            val dashboard = remember(groups, apps, days, today) { dashboard() }
            val sorted = remember(groups, kinds, isSorted) { kinds?.takeIf { !isSorted }?.let { PhoneApps.sort(this, groups, it) } }
            VirtualCompanionTheme(typography = RoundTypography) {
                ScreenTimeScreen(
                    state = ScreenTimeState(
                        isOn, hasUsageAccess, CompanionService.isRunning, groups, apps, dashboard, if (hasTests) isFast else null,
                        ideas, sorted?.takeIf { it != groups }
                    ),
                    onSwitch = ::switch,
                    onGroups = ::save,
                    onSort = { new ->
                        new?.let(::save)
                        settings.isSorted = true
                        isSorted = true
                    },
                    onIdeas = {
                        settings.ideas = it
                        ideas = it
                    },
                    onOpenUsageSettings = { openSettings(Settings.ACTION_USAGE_ACCESS_SETTINGS) },
                    onSwitchOnCompanion = ::switchOnCompanion,
                    onTest = settings::test,
                    onFast = {
                        settings.fastSince = if (it) System.currentTimeMillis() else 0L
                        isFast = it
                    },
                    onBack = ::finish
                )
            }
        }
        lifecycleScope.launch {
            kinds = withContext(Dispatchers.IO) { PhoneApps.kinds(this@ScreenTimeActivity) }
            apps = withContext(Dispatchers.IO) { PhoneApps.all(this@ScreenTimeActivity) }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) {
                val app = applicationContext
                while (true) {
                    val chosen = groups.flatMapTo(mutableSetOf()) { it.apps }
                    val date = LocalDate.now()
                    // the days before only change when other apps are chosen, or at midnight
                    if (hasUsageAccess && (date != readOn || !readFor.containsAll(chosen))) {
                        days = withContext(Dispatchers.IO) { ScreenTimeDays.update(app, chosen) }
                        readOn = date
                        readFor = chosen
                    }
                    today = withContext(Dispatchers.IO) { ScreenTimeDays.today(app) }
                    // new apps and the permission should not have to wait
                    withTimeoutOrNull(REFRESH_MS) { snapshotFlow { groups to hasUsageAccess }.drop(1).first() }
                }
            }
        }
    }

    private fun dashboard(): Dashboard? {
        val there = apps?.mapTo(mutableSetOf()) { it.id } ?: return null
        return Dashboard.of(groups.filterNot { it.isQuiet }, days, today ?: return null) { it in there }
    }

    override fun onResume() {
        super.onResume()
        // the user may come back from the Android settings
        isOn = settings.isOn
        hasUsageAccess = UsageAccess.isAllowed(this)
        isFast = settings.fastSince > 0L
    }

    private fun switch(on: Boolean) {
        // the first time it puts all known apps into their categories
        if (on && settings.groups == null) {
            save(PhoneApps.sort(this, emptyList(), PhoneApps.kinds(this)))
            settings.isSorted = true
            isSorted = true
        }
        settings.isOn = on
        isOn = on
    }

    private fun save(new: List<AppGroup>) {
        settings.groups = new
        groups = new
    }

    private fun switchOnCompanion() {
        // the first page also asks for the permission
        if (Settings.canDrawOverlays(this)) ContextCompat.startForegroundService(this, Intent(this, CompanionService::class.java))
        else finish()
    }
}
