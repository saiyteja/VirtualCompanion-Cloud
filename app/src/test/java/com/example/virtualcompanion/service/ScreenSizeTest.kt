package com.example.virtualcompanion.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The places a character may take on a phone with 1080 x 2400 pixels, a window of 600 x 552 and density 3. */
class ScreenSizeTest {

    private val screen = ScreenSize(width = 1080, height = 2400, topInset = 90, bottomInset = 60)

    private fun bounds(model: CompanionModel) = screen.boundsFor(model, 600, 552, 3f)

    @Test
    fun dogKeepsSomeDistanceFromTheBottom() =
        assertEquals(MovementBounds(minX = -90, maxX = 570, minY = 0, maxY = 1740), bounds(CompanionModel.CORGI))

    @Test
    fun everyOrangeCreatureReachesTheSidesAndStandsOnTheBottom() {
        for (model in CompanionModel.entries.filter { it.isOrange }) {
            assertEquals(MovementBounds(minX = -144, maxX = 624, minY = -54, maxY = 1776), bounds(model))
        }
    }

    @Test
    fun monkeyTouchesTheSidesAndTheSystemBars() {
        val side = (600 * MonkeyMovementController.SIDE_PADDING).toInt()
        val below = (552 * MonkeyMovementController.SPACE_BELOW_FEET).toInt()
        val above = (552 * MonkeyMovementController.SPACE_ABOVE_HEAD).toInt()
        assertEquals(
            MovementBounds(minX = -side, maxX = 480 + side, minY = 90 - above, maxY = 1788 + below),
            bounds(CompanionModel.BLUE_MONKEY)
        )
    }

    @Test
    fun standsOnTheEdgeOfTheScreenUnlessThereAreButtons() {
        fun feet(screen: ScreenSize) =
            screen.boundsFor(CompanionModel.BLUE_MONKEY, 600, 552, 3f).maxY + 552 * (1f - MonkeyMovementController.SPACE_BELOW_FEET)
        assertEquals("the thin line for gestures", 2400f, feet(ScreenSize(1080, 2400, 130, 60, floorInset = 0)), 1f)
        assertEquals("a bar with three buttons", 2256f, feet(ScreenSize(1080, 2400, 130, 144, floorInset = 144)), 1f)
    }

    @Test
    fun feetOfTheMonkeyAreNeverBelowTheScreen() {
        // high status bar with a camera and a thin gesture bar, as on many phones
        for (screen in listOf(ScreenSize(1080, 2400, 130, 48), ScreenSize(1440, 3168, 160, 0), ScreenSize(720, 1480, 48, 48))) {
            for (height in listOf(200, 552, 900)) {
                val b = screen.boundsFor(CompanionModel.BLUE_MONKEY, height, height, 3f)
                val feet = b.maxY + height * (1f - MonkeyMovementController.SPACE_BELOW_FEET)
                val crown = feet - height * MonkeyMovementController.HEIGHT_IN_WINDOW
                assertTrue("$screen feet $feet", feet <= screen.height - screen.bottomInset + 1f)
                assertTrue("$screen stands on the bar", feet >= screen.height - screen.bottomInset - 1f)
                assertTrue("$screen crown $crown", crown > screen.topInset)
                assertEquals(screen.topInset.toFloat(), b.minY + height * MonkeyMovementController.SPACE_ABOVE_HEAD, 1f)
            }
        }
    }

    @Test
    fun windowLargerThanTheScreenStillHasOnePlace() {
        val b = ScreenSize(300, 300, 0, 0).boundsFor(CompanionModel.CORGI, 900, 900, 1f)
        assertEquals(b.minX, b.maxX)
        assertEquals(b.minY, b.maxY)
    }
}
