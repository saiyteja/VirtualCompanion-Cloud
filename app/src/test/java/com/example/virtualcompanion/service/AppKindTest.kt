package com.example.virtualcompanion.service

import android.content.pm.ApplicationInfo
import com.example.virtualcompanion.service.MonkeyBrain.DayTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class AppKindTest {
    private val none = ApplicationInfo.CATEGORY_UNDEFINED
    private val insta = "com.instagram.android"
    private val tube = "com.google.android.youtube"
    private val netflix = "com.netflix.mediaclient"
    private fun sort(all: List<AppGroup>, vararg found: Pair<AppKind, List<String>>, isOld: (AppGroup) -> Boolean = { false }) =
        AppGroups.sort(all, found.toMap(), { it.name }, isOld)

    @Test
    fun everyAppFindsItsCategory() {
        assertEquals(AppKind.SOCIAL, AppKind.of(insta, ApplicationInfo.CATEGORY_SOCIAL))
        assertEquals(AppKind.VIDEOS, AppKind.of(tube, ApplicationInfo.CATEGORY_VIDEO))
        assertEquals(AppKind.MOVIES, AppKind.of(netflix, ApplicationInfo.CATEGORY_VIDEO))
        assertEquals(AppKind.GAMES, AppKind.of("com.some.game", ApplicationInfo.CATEGORY_GAME))
        assertEquals(AppKind.NEWS, AppKind.of("com.some.paper", ApplicationInfo.CATEGORY_NEWS))
        // what is known by name counts more than what the app says
        assertEquals(AppKind.SOCIAL, AppKind.of("com.twitter.android", ApplicationInfo.CATEGORY_NEWS))
        // people need to chat
        assertNull(AppKind.of("com.whatsapp", ApplicationInfo.CATEGORY_SOCIAL))
        assertNull(AppKind.of("com.some.clock", none))
    }

    @Test
    fun theFirstSortingMakesAGroupOfEveryCategory() {
        val all = sort(emptyList(), AppKind.VIDEOS to listOf(tube), AppKind.SOCIAL to listOf(insta), AppKind.MOVIES to listOf(netflix))
        assertEquals(listOf("SOCIAL", "VIDEOS", "MOVIES"), all.map { it.name })
        assertEquals(listOf(10 to 30, 30 to 60, 30 to 60), all.map { it.breakMin to it.askMin })
        assertEquals(listOf(false, false, true), all.map { it.isQuiet })
        assertEquals(3, all.map { it.id }.toSet().size)
        assertEquals(all, sort(all, AppKind.VIDEOS to listOf(tube), AppKind.SOCIAL to listOf(insta)))
    }

    @Test
    fun whatTheUserHasMadeStaysAsItIs() {
        val old = AppGroup(1, "Social media", listOf(insta, "own"))
        val mine = AppGroup(2, "Mine", listOf(tube), 5, 10)
        val single = AppGroup(3, null, listOf("game"))
        val all = sort(
            listOf(old, mine, single), AppKind.SOCIAL to listOf(insta), AppKind.VIDEOS to listOf(tube), AppKind.GAMES to listOf("game", "new")
        ) { it === old || it.id == 1 }
        assertEquals(old.copy(apps = listOf("own")), all.find { it.id == 1 })
        assertTrue(mine in all && single in all)
        assertEquals(listOf(insta), all.find { it.kind == AppKind.SOCIAL }?.apps)
        assertEquals(listOf("new"), all.find { it.kind == AppKind.GAMES }?.apps)
        assertNull(all.find { it.kind == AppKind.VIDEOS })
        assertEquals(all.size, all.map { it.id }.toSet().size)
    }

    @Test
    fun anAppTakenOutOfTheMoviesHasTimes() {
        val all = AppGroups.single(sort(emptyList(), AppKind.MOVIES to listOf(netflix, "b")), netflix)
        assertFalse(all.find { netflix in it.apps }!!.isQuiet)
        assertTrue(all.find { "b" in it.apps }!!.isQuiet)
        assertEquals(1, AppGroups.removeGroup(all, all[0].id).size)
    }

    @Test
    fun categoriesAndPicturesAreKeptAsText() {
        val all = sort(emptyList(), AppKind.GAMES to listOf("a", "b")) + AppGroup(7, "Cricket | live: now", listOf("c"), picture = "sport") + AppGroup(8, null, listOf("d"))
        assertEquals(all, AppGroups.read(AppGroups.write(all)))
        assertEquals(AppGroup(3, "Old", listOf("a"), 15, 30), AppGroups.read("3|15|30|a|Old").single())
        assertNull(AppGroups.read("3:NEWER:|15|30|a|Old").single().kind)
    }

    @Test
    fun usualTimesComeBack() {
        val games = sort(emptyList(), AppKind.GAMES to listOf("a")).single()
        assertTrue(games.hasUsualTimes)
        val changed = games.copy(askMin = 90)
        assertFalse(changed.hasUsualTimes)
        assertEquals(games, changed.withUsualTimes())
        assertEquals(15 to 30, AppGroup(1, "x", listOf("a"), 5, 5).withUsualTimes().let { it.breakMin to it.askMin })
    }

    // ------------------------------------------------------------ ideas

    @Test
    fun ownIdeasAreSaidAndOthersCanBeSwitchedOff() {
        val own = OwnIdea("Call mum", setOf(DayTime.NIGHT))
        var choice = IdeaChoice(ScreenTimeIdea.entries.toSet(), listOf(own))
        val words = ScreenTimeWords(Random(1)) { choice }
        // the only one may be said again
        repeat(3) { assertEquals("Call mum", words.idea(DayTime.NIGHT)?.own) }
        assertNull(words.idea(DayTime.DAY))
        choice = IdeaChoice(setOf(ScreenTimeIdea.BED), listOf(own))
        val said = List(50) { words.idea(DayTime.NIGHT) }
        assertEquals(setOf(MonkeyIdea(ScreenTimeIdea.EYES), MonkeyIdea(own = "Call mum")), said.toSet())
        assertEquals(SpeechLook.IDEA, MonkeyIdea(own = "x").look)
    }

    @Test
    fun ownIdeasAreKeptAsText() {
        val all = listOf(OwnIdea("Read | 5 pages", setOf(DayTime.EVENING, DayTime.MORNING)), OwnIdea("Öfter raus!", setOf(DayTime.DAY)))
        assertEquals(all, OwnIdea.read(OwnIdea.write(all)))
        assertTrue(OwnIdea.read("").isEmpty())
        assertTrue(OwnIdea.read("nonsense\nDAY|\nNOON|x").isEmpty())
    }

    // ------------------------------------------------------------ full screen

    private val min = 60_000L
    private val game = AppGroup(1, null, listOf("game"), breakMin = 20, askMin = 45)

    /** Looks once a second; [say] is what the companion does when it may be seen. */
    private inner class Phone {
        val log = UsageLog()
        val coach = ScreenTimeCoach()
        var now = 10_000 * min
        val start = now
        val said = mutableListOf<Pair<ReminderKind, Int>>()

        fun open(app: String, ms: Long, isFullScreen: Boolean = false) {
            log.on(AppEvent(app, "main", now, true))
            val end = now + ms
            while (now < end) {
                now += 1_000
                coach.look(log, listOf(game), start, now, isHome = app == "home", isFullScreen = isFullScreen)
                val r = coach.reminder
                if (r != null && !isFullScreen) {
                    said += r.kind to r.minutes
                    coach.onShown(now)
                    if (r.kind == ReminderKind.ASK) coach.onNoAnswer()
                    coach.end()
                }
            }
            log.on(AppEvent(app, "main", now, false))
        }
    }

    @Test
    fun afterAGameInFullScreenItIsSaidOnTheHomeScreen() {
        val p = Phone()
        p.open("game", 50 * min, isFullScreen = true)
        assertTrue(p.said.isEmpty())
        p.open("home", min)
        assertEquals(listOf(ReminderKind.LEFT_LATE to 50), p.said)
        // not again after every short look
        p.open("game", 5 * min, isFullScreen = true)
        p.open("home", min)
        assertEquals(1, p.said.size)
        p.open("game", 11 * min, isFullScreen = true)
        p.open("home", min)
        assertEquals(ReminderKind.LEFT_LATE to 66, p.said.last())
    }

    @Test
    fun whenFullScreenEndsInTheAppTheQuestionComesThere() {
        val p = Phone()
        p.open("game", 50 * min, isFullScreen = true)
        p.open("game", 5_000)
        assertEquals(listOf(ReminderKind.ASK to 50), p.said)
        // before the time is over there is nothing to tell afterwards
        val short = Phone()
        short.open("game", 30 * min, isFullScreen = true)
        short.open("home", min)
        assertTrue(short.said.isEmpty())
    }

    @Test
    fun aQuestionThatWasCoveredComesAgainAndAMessageDoesNot() {
        val p = Phone()
        fun look() = p.coach.look(p.log, listOf(game), p.start, p.now, isHome = false)
        p.log.on(AppEvent("game", "main", p.now, true))
        p.now += 20 * min
        look()
        assertEquals(ReminderKind.BREAK, p.coach.reminder?.kind)
        p.coach.onShown(p.now)
        p.coach.onHidden()
        look()
        assertNull(p.coach.reminder)
        p.now += 26 * min
        look()
        p.coach.onShown(p.now)
        p.coach.onHidden()
        assertNull(p.coach.reminder)
        look()
        assertEquals(ReminderKind.ASK, p.coach.reminder?.kind)
    }
}
