package com.example.virtualcompanion

import android.Manifest
import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.example.virtualcompanion.service.BatteryTest
import com.example.virtualcompanion.service.CompanionPlace
import com.example.virtualcompanion.service.CompanionService
import com.example.virtualcompanion.service.CompanionSettings
import com.example.virtualcompanion.service.CompanionSizeChoice
import com.example.virtualcompanion.service.MonkeyBrain
import com.example.virtualcompanion.service.ScreenTimeSettings
import com.example.virtualcompanion.service.UsageAccess
import com.example.virtualcompanion.ui.SettingsScreen
import com.example.virtualcompanion.ui.SettingsState
import com.example.virtualcompanion.ui.TestChoice
import com.example.virtualcompanion.ui.theme.VirtualCompanionTheme

/** The settings page: companion and sounds on or off, where it appears, and the permissions for that. */
class MainActivity : ComponentActivity() {

    private val settings by lazy { CompanionSettings(this) }
    private var place by mutableStateOf(CompanionPlace.EVERYWHERE)
    private var sounds by mutableStateOf(true)
    private var dances by mutableStateOf(true)
    private var greets by mutableStateOf(true)
    private var battery by mutableStateOf(true)
    private var toys by mutableStateOf(true)
    private var phone by mutableStateOf(true)
    private var size by mutableStateOf<CompanionSizeChoice?>(null)
    private var testTime by mutableStateOf<MonkeyBrain.DayTime?>(null)
    private var testAwayMin by mutableStateOf(0)
    private var testBattery by mutableStateOf<BatteryTest?>(null)
    private var mayDisplayOverApps by mutableStateOf(false)
    private var hasUsageAccess by mutableStateOf(false)
    private var screenTime by mutableStateOf(false)

    /** The user switched the companion on and was sent to the Android settings first. */
    private var startsAfterPermission = false

    // it also runs without the notification
    private val askForNotification =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { startCompanion() }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        startsAfterPermission = savedInstanceState?.getBoolean(KEY_STARTS) ?: false
        enableEdgeToEdge()
        // Android draws the user's own wallpaper behind the page; HomePreview leaves a hole for it
        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        setContent {
            VirtualCompanionTheme {
                SettingsScreen(
                    state = SettingsState(
                        CompanionService.isRunning, sounds, dances, greets, battery, toys, phone, size, place,
                        mayDisplayOverApps, hasUsageAccess, screenTime,
                        if (settings.hasTests) TestChoice(testTime, testAwayMin, testBattery) else null
                    ),
                    onRunningChange = { if (it) switchOn() else switchOff() },
                    onSoundsChange = {
                        settings.sounds = it
                        sounds = it
                    },
                    onDancesChange = {
                        settings.dancesToMusic = it
                        dances = it
                    },
                    onGreetsChange = {
                        settings.greets = it
                        greets = it
                    },
                    onBatteryChange = {
                        settings.reactsToBattery = it
                        battery = it
                    },
                    onToysChange = {
                        settings.takesToys = it
                        toys = it
                    },
                    onPhoneChange = {
                        settings.reactsToPhone = it
                        phone = it
                    },
                    onSizeChange = {
                        settings.sizeDp = it.dp
                        size = it
                    },
                    onPlaceChange = {
                        settings.place = it
                        place = it
                    },
                    onTest = {
                        settings.test(it.time, it.awayMin)
                        testTime = it.time
                        testAwayMin = it.awayMin
                    },
                    onBatteryTest = {
                        settings.testBattery(it)
                        testBattery = it
                    },
                    onToyTest = settings::testToy,
                    onPhoneTest = settings::testPhone,
                    onOpenOverlaySettings = ::openOverlaySettings,
                    onOpenUsageSettings = { openSettings(Settings.ACTION_USAGE_ACCESS_SETTINGS) },
                    onOpenScreenTime = { startActivity(Intent(this, ScreenTimeActivity::class.java)) }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // the user may come back from the Android settings
        place = settings.place
        sounds = settings.sounds
        dances = settings.dancesToMusic
        greets = settings.greets
        battery = settings.reactsToBattery
        toys = settings.takesToys
        phone = settings.reactsToPhone
        size = settings.sizeChoice
        // it can be pinched while this page is open
        settings.watchSize { size = settings.sizeChoice }
        testTime = settings.testTime
        testAwayMin = settings.testAwayMin
        testBattery = settings.testBattery
        mayDisplayOverApps = Settings.canDrawOverlays(this)
        hasUsageAccess = UsageAccess.isAllowed(this)
        screenTime = ScreenTimeSettings(this).isOn
        if (startsAfterPermission) {
            startsAfterPermission = false
            if (mayDisplayOverApps) switchOn()
        }
    }

    override fun onPause() {
        settings.stopWatching()
        super.onPause()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(KEY_STARTS, startsAfterPermission)
    }

    private fun switchOn() {
        if (!Settings.canDrawOverlays(this)) {
            startsAfterPermission = true
            openOverlaySettings()
            return
        }
        val permission = Manifest.permission.POST_NOTIFICATIONS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED
        ) {
            askForNotification.launch(permission)
        } else {
            startCompanion()
        }
    }

    private fun startCompanion() =
        ContextCompat.startForegroundService(this, Intent(this, CompanionService::class.java))

    private fun switchOff() {
        stopService(Intent(this, CompanionService::class.java))
    }

    private fun openOverlaySettings() = openSettings(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)

    private companion object {
        const val KEY_STARTS = "startsAfterPermission"
    }
}

/** Opens this page of the Android settings for this app; some phones only have the list of all apps. */
internal fun Activity.openSettings(page: String) {
    for (intent in listOf(Intent(page, Uri.parse("package:$packageName")), Intent(page))) {
        try {
            return startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Log.w("MainActivity", "No settings page for $intent", e)
        }
    }
}
