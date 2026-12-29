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
    fun frontAppFollowsTheNewestEntry() {
        val front = FrontApp(setOf("launcher"))
        assertNull(front.isHome)
        front.onOpened("launcher", 100)
        assertEquals(true, front.isHome)
        front.onOpened("chat", 200)
        assertEquals(false, front.isHome)
        // the same list is read again with some overlap
        front.onOpened("launcher", 100)
        front.onOpened("chat", 200)
        assertEquals(false, front.isHome)
        front.onOpened("launcher", 200)
        assertEquals(true, front.isHome)
    }
}
