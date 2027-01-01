// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.jj.callguard.capture.Health
import uk.jj.callguard.data.RecordRule
import uk.jj.callguard.data.Settings
import uk.jj.callguard.logic.ButtonState
import uk.jj.callguard.logic.Heard
import uk.jj.callguard.logic.Output
import uk.jj.callguard.logic.SpeakerButton
import uk.jj.callguard.logic.SpeakerPress
import uk.jj.callguard.logic.SpeakerRule
import uk.jj.callguard.logic.SpeakerRule.Want
import uk.jj.callguard.logic.SpeakerTally

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SpeakerTest {

    /** A pretend phone: looks every 700 ms, and [press] says what happens when the button is pressed. */
    private class Phone(var output: Output = Output.EARPIECE, var button: ButtonState? = ButtonState.UNSAID, val press: Phone.(Int) -> Unit) {
        val p = SpeakerPress(); var presses = 0; var now = 1_000_000L
        fun run(ms: Long, each: Phone.(Long) -> Unit = {}): Phone {
            if (!p.active) p.begin(now)
            val end = now + ms; val from = now
            while (now < end) {
                each(now - from)
                if (p.step(now, output, button) == SpeakerPress.Step.PRESS) { presses++; p.pressed(now); press(presses) }
                now += 700
            }
            return this
        }
    }

    @Test fun onePressIsEnoughWhenItWorks() {
        val ph = Phone { output = Output.SPEAKER }.run(20_000)
        assertEquals(1, ph.presses); assertTrue(ph.p.cameOn); assertFalse(ph.p.active)
    }

    @Test fun triesAgainWhenItDidntComeOn() {
        val ph = Phone { n -> if (n == 2) output = Output.SPEAKER }.run(20_000)
        assertEquals(2, ph.presses); assertTrue(ph.p.cameOn)
    }

    @Test fun triesAgainWhenThePhonePutsItBack() {
        // On for less than a second and a half, as when the call connects and the phone resets the sound.
        var until = 0L
        val ph = Phone { n -> output = Output.SPEAKER; if (n == 1) until = now + 900 }
        ph.run(20_000) { if (until > 0 && now > until) { output = Output.EARPIECE; until = 0 } }
        assertEquals(2, ph.presses); assertTrue(ph.p.cameOn)
    }

    /** Each press takes [delay] to work, then flips the speaker whichever way it is by then. Presses in [lost] do nothing. */
    private fun slow(lost: Set<Int> = emptySet(), delay: (Int) -> Long): Phone {
        val due = sortedSetOf<Long>()
        val ph = Phone { n -> if (n !in lost) due += now + delay(n) }
        return ph.run(60_000) { while (due.isNotEmpty() && due.first() <= now) { due.pollFirst(); output = if (output == Output.SPEAKER) Output.EARPIECE else Output.SPEAKER } }
    }

    @Test fun endsOnEvenOnASlowPhone() {
        val delays = (200L..3_600L step 200).toList()
        for (a in delays) for (b in delays) assertEquals("presses taking $a and $b ms", Output.SPEAKER, slow { if (it % 2 == 1) a else b }.output)
        // Presses the phone ignores are made up for.
        for (lost in listOf(setOf(1), setOf(1, 2), setOf(1, 2, 3), setOf(2), setOf(1, 3), setOf(1, 2, 3, 4)))
            for (d in delays) assertEquals("ignoring $lost, then $d ms", Output.SPEAKER, slow(lost) { d }.output)
    }

    @Test fun waitsForTheCallScreen() {
        val ph = Phone(button = null) { output = Output.SPEAKER }
        ph.run(20_000) { if (it > 12_000) button = ButtonState.OFF }
        assertEquals(1, ph.presses); assertTrue(ph.p.cameOn)
    }

    @Test fun alreadyOnIsLeftAlone() {
        assertEquals(0, Phone(output = Output.SPEAKER) { output = Output.EARPIECE }.run(20_000).presses)
        assertEquals(0, Phone(button = ButtonState.ON) { }.run(20_000).presses)
    }

    @Test fun neverFightsThePerson() {
        // Came on, then they tapped Speaker to turn it off.
        val ph = Phone { output = Output.SPEAKER }
        ph.run(30_000) { if (it > 8_000) output = Output.EARPIECE }
        assertEquals(1, ph.presses); assertFalse(ph.p.active)
        // On earphones: one press, as before, and no more.
        assertEquals(1, Phone(output = Output.HEADSET) { }.run(30_000).presses)
    }

    @Test fun givesUp() {
        // Never more than five presses, and nothing at all after a minute.
        assertEquals(5, Phone { }.run(70_000).presses)
        val late = Phone(button = null) { output = Output.SPEAKER }
        late.run(90_000) { if (it > 62_000) button = ButtonState.OFF }
        assertEquals(0, late.presses); assertFalse(late.p.cameOn)
        // Can't tell whether it came on: pressing again could turn it off.
        assertEquals(1, Phone(output = Output.UNKNOWN) { }.run(30_000).presses)
    }

    @Test fun readsTheButton() {
        for (w in listOf("Speaker", "Lautsprecher", "Haut-parleur", "Altavoz", "Vivavoce", "Viva-voz", "Динамик", "Громкая связь", "Hoparlör", "स्पीकर", "扬声器", "免提")) assertTrue(w, SpeakerButton.matches(w, ""))
        assertTrue(SpeakerButton.matches("", "com.android.incallui:id/speaker_button"))
        for (w in listOf("Mute", "Hold", "Доп. громкость", "Extra volume", "Keypad", "Завершить")) assertFalse(w, SpeakerButton.matches(w, "com.samsung.android.incallui:id/button"))
        fun st(l: String, c: Boolean = false, on: Boolean = false, sel: Boolean = false) = SpeakerButton.state(l, c, on, sel)
        assertEquals(ButtonState.ON, st("Speaker", c = true, on = true)); assertEquals(ButtonState.OFF, st("Speaker", c = true))
        assertEquals(ButtonState.ON, st("Speaker", sel = true)); assertEquals(ButtonState.UNSAID, st("Speaker"))
        assertEquals(ButtonState.ON, st("Speaker, On")); assertEquals(ButtonState.OFF, st("Speaker, Off, button"))
        assertEquals(ButtonState.OFF, st("Turn on speaker")); assertEquals(ButtonState.ON, st("Turn off speaker"))
    }

    @Test fun whichCallsGoOnTheSpeaker() {
        fun want(rule: RecordRule, incoming: Boolean, number: String, known: Boolean = false, emergency: Boolean = false, auto: Boolean = true, waited: Boolean = false) =
            SpeakerRule.want(auto, rule, incoming, number, known, emergency, waited)
        val u = RecordRule.UNKNOWN; val all = RecordRule.ALL
        // The bug in 1.0.5: a stranger the person rang was recorded with the speaker off.
        assertEquals(Want.YES, want(u, false, "02079460000"))
        assertEquals(Want.NO, want(u, false, "07700900111", known = true))
        assertEquals(Want.YES, want(u, true, "02079460000")); assertEquals(Want.YES, want(u, true, ""))
        assertEquals(Want.WHEN_KNOWN, want(u, false, "")); assertEquals(Want.WHEN_KNOWN, want(u, false, "", waited = true))
        assertEquals(Want.WHEN_KNOWN, want(all, false, "")); assertEquals(Want.YES, want(all, false, "", waited = true))
        assertEquals(Want.YES, want(all, false, "07700900111", known = true)); assertEquals(Want.YES, want(all, true, "07700900111", known = true))
        assertEquals(Want.NO, want(all, false, "999", emergency = true)); assertEquals(Want.NO, want(u, false, "112", emergency = true))
        assertEquals(Want.NO, want(all, true, "02079460000", auto = false))
        assertEquals(Want.YES, want(RecordRule.MANUAL, true, "07700900111", known = true))
    }

    private fun tally(vararg o: Output) = SpeakerTally().apply { o.forEachIndexed { i, x -> add(1_000 + i * 1_500L, x) } }.result()

    @Test fun sayWhatReallyHappened() {
        val s = Output.SPEAKER; val e = Output.EARPIECE; val h = Output.HEADSET
        assertEquals(Heard.ON, tally(e, e, e, s, s, s, s, s, s))          // slow to come on, then on throughout
        assertEquals(Heard.OFF, tally(e, e, e, e, e, e, e))
        assertEquals(Heard.HEADSET, tally(h, h, h, h, h, h, h))
        assertEquals(Heard.PART, tally(s, s, s, s, s, s, e, e, e, e))
        assertEquals(Heard.ON, tally(e, s)); assertEquals(Heard.OFF, tally(e)) // very short calls
        assertEquals(Heard.UNKNOWN, tally()); assertEquals(Heard.UNKNOWN, tally(Output.UNKNOWN))
    }

    @Test fun labels() {
        for (base in listOf("Phone voice", "Phone microphone")) for (h in Heard.entries) {
            val saved = Shown.captured(base, h)
            assertEquals(h, Shown.heard(saved)); assertEquals(h, Shown.heard(saved + Shown.SILENT))
            assertEquals("no wording for \"$saved\"", saved, Shown.capture(saved))
            if (h == Heard.ON || h == Heard.UNKNOWN) assertNull(Shown.sideNote(saved)) else assertTrue(Shown.sideNote(saved)!!.isNotBlank())
        }
        // Recordings from the phone's own recorder have both sides and never get the note.
        assertNull(Shown.sideNote(Shown.SAMSUNG))
    }

    @Test fun homeSaysOnlyYourSide() {
        val h = Health(allGranted, keeperOn = true, sdk = 35)
        val t = h.problems(Settings(onboarded = true, captureProblem = Shown.ONE_SIDE)).single()
        assertEquals("Only your side may have been recorded", t.title); assertTrue(t.detail.contains("speaker was off"))
        assertTrue(h.problems(Settings(onboarded = true, captureProblem = Shown.ONE_SIDE_HEADSET)).single().detail.contains("Bluetooth"))
        assertEquals("The last call wasn't recorded properly", h.problems(Settings(onboarded = true, captureProblem = Shown.SILENCE)).single().title)
        assertTrue(Settings.fromJson(Settings(guideSeen = true).toJson()).guideSeen)
    }

    @Test fun everyLanguageHasTheNewWords() {
        try {
            for (l in Str.LANGUAGES) {
                Str.choose(l)
                for (id in listOf(R.string.only_your_side, R.string.cant_hear_headset, R.string.g1_intro, R.string.g6_a1)) assertTrue(Str.t(id).length > 5)
                // Filling the gaps must work in every language.
                Str.f(R.string.g2_s1, "a", "b", "c"); Str.f(R.string.g3_intro, "a", "b"); Str.f(R.string.guide_part, 1, 6); Str.f(R.string.g6_a2, "a", "b")
                Str.f(R.string.g6_a4, "a", "b"); Str.f(R.string.g6_a5, "a", "b"); Str.f(R.string.g5_s3, "a"); Str.f(R.string.g5_s4, "a"); Str.f(R.string.g2_s5, "a")
            }
        } finally { Str.choose("") }
    }
}
