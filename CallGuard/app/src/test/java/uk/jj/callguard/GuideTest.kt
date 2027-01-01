// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.callguard.data.CallRecord
import uk.jj.callguard.data.Direction
import uk.jj.callguard.data.Source
import uk.jj.callguard.data.Store
import uk.jj.callguard.data.ThemeMode
import uk.jj.callguard.ui.CallGuardRoot
import uk.jj.callguard.ui.LockGate
import uk.jj.callguard.ui.Nav
import uk.jj.callguard.ui.Route
import java.io.File
import java.nio.file.Files

/** The guide, drawn in full (a tall screen) so every line can be checked by eye. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w360dp-h1900dp-xhdpi", sdk = [35])
class GuideTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val out = "build/shots"
    private val now = 1796385600000L

    @After fun back() = Str.choose("")

    private fun store(theme: ThemeMode = ThemeMode.LIGHT) = Store(File(Files.createTempDirectory("g").toFile(), "callguard.dat"), PlainSealer()).apply {
        updateSettings { it.copy(onboarded = true, theme = theme, reduceMotion = true, setupAt = now - 9_000_000, importFrom = now - 9_000_000) }
        addCall(CallRecord(1, now - 3_600_000, 95_000, "02079460000", direction = Direction.OUT, source = Source.BUILTIN, file = "a", sha256 = "9f2c4be1a07d55e3c18b6f0de2a94471b0c3e8a5d6f7e1c2a3b4c5d6e7f80912", size = 900_000, heard = true, capture = "Phone voice, speaker off"))
    }

    private fun settle(ms: Long = 1600) { compose.waitForIdle(); repeat(3) { compose.mainClock.advanceTimeByFrame() }; compose.waitForIdle(); compose.mainClock.advanceTimeBy(ms); compose.waitForIdle() }
    private fun shot(name: String) { settle(); compose.onRoot().captureRoboImage("$out/$name.png") }

    private fun walk(tag: String, s: Store = store()) {
        val nav = Nav()
        compose.mainClock.autoAdvance = false
        compose.setContent { CallGuardRoot(s, FakePlatform(now), LockGate(), nav, showOpening = false) }
        compose.mainClock.advanceTimeBy(1500)
        compose.onNodeWithTag("guide-card").assertExists()
        s.updateSettings { it.copy(captureProblem = Shown.ONE_SIDE) }
        shot("g_${tag}_home")
        nav.go(Route.Fix); shot("g_${tag}_fix"); nav.back(); settle()
        compose.onNodeWithTag("guide-open").performClick(); shot("g_${tag}_0")
        // Opening the guide stops the home screen offering it.
        assertTrue(s.settings.value.guideSeen)
        compose.onNodeWithTag("part_0").performClick()
        for (i in 1..6) { shot("g_${tag}_$i"); assertEquals(Route.GuidePart(i - 1), nav.top); compose.onNodeWithTag("guide-next").performClick(); settle() }
        assertEquals(Route.Tabs, nav.top)
        compose.onAllNodesWithTag("guide-card").assertCountEquals(0); compose.onNodeWithTag("guide").assertExists()
        nav.go(Route.Detail(1)); settle(); compose.onNodeWithTag("one-side").assertExists(); shot("g_${tag}_call")
        nav.back(); nav.go(Route.Capture); shot("g_${tag}_capture")
    }

    @Test fun english() = walk("en")
    @Test fun englishDark() = walk("dark", store(ThemeMode.DARK))
    @Test fun german() { Str.choose("de"); walk("de") }
    @Test fun russian() { Str.choose("ru"); walk("ru") }
    @Test fun hindi() { Str.choose("hi"); walk("hi") }
    @Test fun french() { Str.choose("fr"); walk("fr") }
    @Test fun spanish() { Str.choose("es"); walk("es") }
    @Test fun italian() { Str.choose("it"); walk("it") }
    @Test fun portuguese() { Str.choose("pt-BR"); walk("pt") }
    @Test fun turkish() { Str.choose("tr"); walk("tr") }
    @Test fun indonesian() { Str.choose("id"); walk("id") }
    @Test fun chinese() { Str.choose("zh-CN"); walk("zh") }
}
