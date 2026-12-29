package com.example.virtualcompanion.service

import com.example.virtualcompanion.service.CompanionModel.*
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CompanionModelTest {

    @Test
    fun everyCharacterFileIsInTheApp() {
        for (model in CompanionModel.entries) {
            assertTrue("${model.file} is missing", File("src/main/assets/${model.file}").exists())
        }
    }

    @Test
    fun propertiesOfTheCharacters() {
        fun those(property: (CompanionModel) -> Boolean) = CompanionModel.entries.filter(property)
        assertEquals(listOf(BLUE_MONKEY), those { it.isMonkey })
        assertEquals(listOf(ORANGE_V6, ORANGE_V12, ORANGE_M5, ORANGE_M6, ORANGE_M7), those { it.isOrange })
        assertEquals(listOf(ORANGE_V12, ORANGE_M5, ORANGE_M6, ORANGE_M7), those { it.hasV12Face })
        assertEquals(listOf(ORANGE_M7), those { it.hasMovementClips })
    }
}
