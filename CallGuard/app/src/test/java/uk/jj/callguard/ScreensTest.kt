// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import uk.jj.callguard.capture.Health
import uk.jj.callguard.data.CallRecord
import uk.jj.callguard.data.Direction
import uk.jj.callguard.data.RecordRule
import uk.jj.callguard.data.Source
import uk.jj.callguard.data.Store
import uk.jj.callguard.data.Trusted
import uk.jj.callguard.data.Words
import uk.jj.callguard.data.ThemeMode
import uk.jj.callguard.logic.Pin
import uk.jj.callguard.ui.CallGuardRoot
import uk.jj.callguard.ui.CallGuardTheme
import uk.jj.callguard.ui.LockGate
import uk.jj.callguard.ui.Nav
import uk.jj.callguard.ui.OpeningFrame
import uk.jj.callguard.ui.Platform
import uk.jj.callguard.ui.Route
import java.io.File
import java.nio.file.Files

val allGranted = setOf(
    Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_PHONE_STATE, Manifest.permission.READ_CALL_LOG,
    Manifest.permission.READ_CONTACTS, Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.POST_NOTIFICATIONS,
)

class FakePlatform(var clock: Long, var h: Health = Health(allGranted, keeperOn = true, sdk = 35), override val isSamsung: Boolean = true) : Platform {
    val dialled = mutableListOf<String>()
    val deleted = mutableListOf<Long>()
    var verified: Boolean? = true
    override fun health() = h
    override fun verify(rec: CallRecord, onDone: (Boolean?) -> Unit) = onDone(verified)
    override fun deleteCall(rec: CallRecord) { deleted += rec.id }
    override fun countEarlier(onDone: (Int) -> Unit) = onDone(6)
    override fun dial(number: String) { dialled += number }
    override fun openUrl(url: String) {}
    override fun applyLauncher(icon: String, name: String) {}
    override fun canUseBiometric() = true
    override fun askBiometric(onSuccess: () -> Unit) {}
    override fun toast(text: String) {}
    override fun now() = clock
    override val versionName = "0.1.0"
    override val sdk = 35
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h891dp-xxhdpi", sdk = [35])
class ScreensTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val out = "build/shots"
    private val now = 1796385600000L  // Fri 4 Dec 2026, 12:00 GMT
    private val H = 3_600_000L

    private fun calls() = listOf(
        CallRecord(1, now - 1 * H, 252_000, "02079460000", direction = Direction.IN, source = Source.PHONE, file = "a", sha256 = "9f2c4be1a07d55e3c18b6f0de2a94471b0c3e8a5d6f7e1c2a3b4c5d6e7f80912", size = 1_480_000, original = "Call recording 02079460000_261204_105800.m4a", scam = true, evidence = true, heard = true, note = "Said he was from my bank's fraud team and asked me to move my savings to a 'safe account'.", capture = "Samsung call recorder", words = Words.DONE, transcript = scamLines),
        CallRecord(2, now - 3 * H, 95_000, "+447700900123", direction = Direction.IN, source = Source.PHONE, file = "b", sha256 = "11aa", size = 560_000, original = "Call recording 07700900123_261204_085900.m4a", capture = "Samsung call recorder", words = Words.WORKING),
        CallRecord(3, now - 26 * H, 61_000, "01614960000", direction = Direction.OUT, source = Source.BUILTIN, file = "c", sha256 = "22bb", size = 340_000, heard = true, capture = "Phone voice, speaker on", words = Words.DONE, transcript = listOf(uk.jj.callguard.data.Line(0, 5000, "Hi Mum, it's me, just ringing to say I'll be round on Sunday."))),
        CallRecord(5, now - 75 * H, 48_000, "01614960123", direction = Direction.IN, source = Source.BUILTIN, file = "e", sha256 = "44dd", size = 300_000, heard = true, capture = "Phone voice, speaker on", words = Words.DONE, transcript = listOf(uk.jj.callguard.data.Line(0, 6000, "Hello, it's the surgery. Nothing urgent, but the doctor would like to see you about your blood test."), uk.jj.callguard.data.Line(6500, 9000, "Could you come in on Thursday at ten?"))),
        CallRecord(4, now - 50 * H, 410_000, "", direction = Direction.IN, source = Source.PHONE, file = "d", sha256 = "33cc", size = 2_100_000, heard = true, capture = "Samsung call recorder", words = Words.DONE, transcript = listOf(uk.jj.callguard.data.Line(0, 9000, "This is HMRC. There is a warrant for your arrest over unpaid tax unless you pay today with gift cards."))),
    )

    private fun store(onboarded: Boolean = true, theme: ThemeMode = ThemeMode.LIGHT, simple: Boolean = true, withCalls: Boolean = true, pin: Boolean = true): Store {
        val f = File(Files.createTempDirectory("s").toFile(), "callguard.dat")
        val s = Store(f, PlainSealer())
        val salt = Pin.newSalt()
        s.updateSettings {
            it.copy(onboarded = onboarded, theme = theme, reduceMotion = true, simpleMode = simple, setupAt = now - 100 * H, importFrom = now - 100 * H,
                usePhoneRecorder = false, useBuiltIn = true,
                trusted = listOf(Trusted("Sarah (daughter)", "07700900111", "sarah@example.com"), Trusted("Dave Wilson", "07700900222")),
                pinSalt = if (pin) salt else "", pinHash = if (pin) Pin.hash("1234", salt) else "")
        }
        if (withCalls) calls().forEach { s.addCall(it) }
        return s
    }

    private fun show(s: Store, nav: Nav = Nav(), gate: LockGate = LockGate(), p: FakePlatform = FakePlatform(now)): FakePlatform {
        compose.mainClock.autoAdvance = false
        compose.setContent { CallGuardRoot(s, p, gate, nav, showOpening = false) }
        compose.mainClock.advanceTimeBy(1500)
        return p
    }

    private fun settle(ms: Long = 1600) { compose.waitForIdle(); repeat(3) { compose.mainClock.advanceTimeByFrame() }; compose.waitForIdle(); compose.mainClock.advanceTimeBy(ms); compose.waitForIdle() }
    private fun shot(name: String) { settle(); compose.onRoot().captureRoboImage("$out/$name.png") }
    /** Scrolling animates, so let the clock run while it does. */
    private fun scrollTo(tag: String) { compose.mainClock.autoAdvance = true; compose.onNodeWithTag(tag).performScrollTo(); compose.waitForIdle(); compose.mainClock.autoAdvance = false }

    @Test fun opening() {
        val a = androidx.compose.runtime.mutableFloatStateOf(0.1f)
        compose.mainClock.autoAdvance = false
        compose.setContent { CallGuardTheme(ThemeMode.LIGHT, 1f, false) { OpeningFrame("CallGuard", a.floatValue) } }
        for ((i, v) in listOf(0.12f, 0.3f, 0.45f, 0.6f, 0.75f, 1f).withIndex()) { a.floatValue = v; compose.mainClock.advanceTimeByFrame(); compose.waitForIdle(); compose.onRoot().captureRoboImage("$out/00_opening_$i.png") }
    }

    @Test fun simpleHome() { show(store()); shot("01_simple_home") }

    @Test fun simpleHomeDark() { show(store(theme = ThemeMode.DARK)); shot("02_simple_home_dark") }

    @Test fun needsFix() {
        val p = FakePlatform(now, Health(setOf(Manifest.permission.READ_CALL_LOG), keeperOn = false, sdk = 35), isSamsung = false)
        val s = store(withCalls = false)
        s.updateSettings { it.copy(useBuiltIn = true, usePhoneRecorder = false) }
        val nav = Nav()
        show(s, nav, p = p); shot("03_needs_fix")
        nav.go(Route.Fix); shot("04_fix_screen")
    }

    @Test fun fullTabs() {
        val nav = Nav()
        show(store(simple = false), nav); shot("05_full_calls")
        nav.tab = 1; shot("06_full_evidence")
        nav.tab = 2; shot("07_full_help")
        nav.tab = 3; shot("08_full_settings")
    }

    @Test fun detail() {
        val nav = Nav()
        show(store(), nav)
        nav.go(Route.Detail(1)); shot("09_detail_scam")
        scrollTo("sha"); shot("10_detail_proof")
    }

    @Test fun deleteNeedsPinForEvidence() {
        val nav = Nav()
        val p = show(store(), nav)
        nav.go(Route.Detail(1)); settle()
        scrollTo("delete"); compose.onNodeWithTag("delete").performClick(); shot("11_delete_evidence_warning")
        assertTrue(p.deleted.isEmpty())
    }

    @Test fun helpAndRights() {
        val nav = Nav()
        show(store(), nav)
        nav.go(Route.Help); shot("12_help")
        nav.go(Route.Rights); shot("13_rights")
    }

    @Test fun lock() { show(store(), gate = LockGate().apply { locked = true }); shot("14_lock") }

    @Test fun setupSteps() {
        val s = store(onboarded = false, withCalls = false, pin = false)
        show(s)
        shot("20_setup_welcome")
        val names = listOf("21_setup_text", "22_setup_pin")
        for (n in names) { compose.onNodeWithTag("next").performClick(); shot(n) }
    }

    @Test fun setupLater() {
        val s = store(onboarded = false, withCalls = false)
        val p = FakePlatform(now, Health(setOf(Manifest.permission.READ_CALL_LOG), keeperOn = false, sdk = 35))
        compose.mainClock.autoAdvance = false
        compose.setContent { CallGuardRoot(s, p, LockGate(), Nav(), showOpening = false) }
        settle()
        repeat(3) { compose.onNodeWithTag("next").performClick(); settle(400) }
        shot("23_setup_allow")
        compose.onNodeWithTag("next").performClick(); shot("24_setup_recorder")
        compose.onNodeWithTag("next").performClick(); shot("24b_setup_voices")
        compose.onNodeWithTag("next").performClick(); shot("25_setup_rule")
        compose.onNodeWithTag("next").performClick(); shot("27_setup_done")
        compose.onNodeWithTag("next").performClick(); settle()
        assertEquals(true, s.settings.value.onboarded)
        assertEquals(RecordRule.UNKNOWN, s.settings.value.rule)
        // CallGuard's own silent recorder is the default, Samsung included.
        assertEquals(true, s.settings.value.useBuiltIn); assertEquals(false, s.settings.value.usePhoneRecorder)
    }

    @Test fun keeperStepOtherPhones() {
        val s = store(withCalls = false)
        s.updateSettings { it.copy(useBuiltIn = true, usePhoneRecorder = false) }
        val nav = Nav()
        show(s, nav, p = FakePlatform(now, Health(allGranted, keeperOn = false, sdk = 35), isSamsung = false))
        nav.go(Route.Capture); shot("28_capture_other_phone")
    }

    @Test fun stage2Detail() {
        val nav = Nav()
        show(store(), nav)
        nav.go(Route.Detail(1)); shot("30_detail_warnings")
        scrollTo("transcript"); shot("31_detail_transcript")
        scrollTo("pack"); shot("32_detail_act")
        nav.back(); nav.go(Route.Detail(2)); scrollTo("transcript"); shot("33_detail_writing")
        // An ordinary call that says "urgent": no red card, the word only marked lightly.
        nav.back(); nav.go(Route.Detail(5))
        compose.onAllNodesWithTag("warnings").assertCountEquals(0)
        scrollTo("transcript"); compose.onNodeWithTag("check-words").assertExists(); shot("42_detail_ordinary")
    }

    @Test fun stage2Screens() {
        val nav = Nav()
        show(store(), nav)
        nav.go(Route.Trusted); shot("34_trusted")
        nav.back(); nav.go(Route.Words); shot("35_words")
        nav.back(); nav.go(Route.Settings); shot("36_settings")
        nav.home(); shot("37_home_warnings")
    }

    @Test fun stage2FullEvidence() {
        val nav = Nav()
        show(store(simple = false, theme = ThemeMode.DARK), nav)
        nav.tab = 1; shot("38_evidence_dark")
        nav.go(Route.Detail(1)); shot("39_detail_dark")
    }

    @Test fun guideAndOneSide() {
        val nav = Nav()
        val s = store(withCalls = false)
        s.addCall(CallRecord(9, now - 1 * H, 95_000, "02079460000", direction = Direction.OUT, source = Source.BUILTIN, file = "a", sha256 = "9f2c4be1", size = 900_000, heard = true, capture = "Phone voice, speaker off"))
        show(s, nav)
        nav.go(Route.GuidePart(0)); shot("43_guide_voices")
        nav.back(); nav.go(Route.Detail(9)); settle(); compose.onNodeWithTag("one-side").assertExists(); shot("44_one_side")
    }

    @Test fun backupScreen() {
        val nav = Nav()
        val s = store()
        s.updateSettings { it.copy(backupKey = "a2V5", backupSalt = "c2FsdA==", backupAuto = true, backupFolderName = "CallGuard backups", backupLastAt = now - 20 * H) }
        show(s, nav)
        nav.go(Route.Backup); shot("41_backup")
    }
}
