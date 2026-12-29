package com.example.virtualcompanion.service

import org.junit.Assert.assertEquals
import org.junit.Test

/** The places a character may take on a phone with 1080 x 2400 pixels, a window of 600 x 552 and density 3. */
class ScreenSizeTest {

    private val screen = ScreenSize(width = 1080, height = 2400, topInset = 90, bottomInset = 60)

    private fun bounds(model: CompanionModel) = screen.boundsFor(model, 600, 552, 3f)

    @Test
    fun dogKeepsSomeDistanceFromTheBottom() =
        assertEquals(MovementBounds(minX = -90, maxX = 570, minY = -90, maxY = 1740), bounds(CompanionModel.CORGI))

    @Test
    fun everyOrangeCreatureReachesTheSidesAndStandsOnTheBottom() {
        for (model in CompanionModel.entries.filter { it.isOrange }) {
            assertEquals(MovementBounds(minX = -144, maxX = 624, minY = -144, maxY = 1776), bounds(model))
        }
    }

    @Test
    fun monkeyTouchesAllFourEdges() {
        val side = (600 * MonkeyMovementController.SIDE_PADDING).toInt()
        val below = (552 * MonkeyMovementController.SPACE_BELOW_FEET).toInt()
        val above = (552 * MonkeyMovementController.SPACE_ABOVE_HEAD).toInt()
        assertEquals(
            MovementBounds(minX = -side, maxX = 480 + side, minY = -above, maxY = 1788 + below),
            bounds(CompanionModel.BLUE_MONKEY)
        )
    }

    @Test
    fun windowLargerThanTheScreenStillHasOnePlace() {
        val b = ScreenSize(300, 300, 0, 0).boundsFor(CompanionModel.CORGI, 900, 900, 1f)
        assertEquals(b.minX, b.maxX)
        assertEquals(b.minY, b.maxY)
    }
}
