package com.example.virtualcompanion.service

import com.example.virtualcompanion.service.CompanionPlace.EVERYWHERE
import com.example.virtualcompanion.service.CompanionPlace.HOME_SCREEN
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionPresenceTest {

    @Test
    fun neverSeenWhileLocked() {
        for (place in CompanionPlace.entries) for (isHome in listOf(true, false, null)) {
            assertFalse(CompanionPresence.maySee(isUnlocked = false, place, isHome))
        }
    }

    @Test
    fun overAllAppsItDoesNotMatterWhichAppIsInFront() {
        for (isHome in listOf(true, false, null)) assertTrue(CompanionPresence.maySee(true, EVERYWHERE, isHome))
    }

    @Test
    fun homeScreenOnlyWaitsUntilTheHomeScreenIsSurelyInFront() {
        assertTrue(CompanionPresence.maySee(true, HOME_SCREEN, true))
        assertFalse(CompanionPresence.maySee(true, HOME_SCREEN, false))
        assertFalse(CompanionPresence.maySee(true, HOME_SCREEN, null))
    }

    @Test
    fun withSomethingToSayItComesOutInOtherAppsButNeverOnTheLockScreen() {
        assertTrue(CompanionPresence.maySee(true, HOME_SCREEN, false, isReminding = true))
        assertFalse(CompanionPresence.maySee(false, HOME_SCREEN, false, isReminding = true))
        assertFalse(CompanionPresence.maySee(false, EVERYWHERE, true, isReminding = true))
    }

    @Test
    fun inFullScreenItIsNeverThereAlsoNotWithSomethingToSay() {
        for (place in CompanionPlace.entries) for (isHome in listOf(true, false, null)) {
            assertFalse(CompanionPresence.maySee(true, place, isHome, isReminding = true, isFullScreen = true))
        }
    }

    @Test
    fun frontAppFollowsTheNewestEntry() {
        val log = UsageLog()
        fun open(app: String, timeMs: Long) = log.on(AppEvent(app, "main", timeMs, true))
        assertNull(log.front)
        open("launcher", 100)
        assertEquals("launcher", log.front)
        open("chat", 200)
        // the same list is read again with some overlap
        open("launcher", 100)
        open("chat", 200)
        assertEquals("chat", log.front)
        open("launcher", 200)
        assertEquals("launcher", log.front)
    }
}
