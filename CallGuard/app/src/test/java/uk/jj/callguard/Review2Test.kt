// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import uk.jj.callguard.capture.Keeper
import uk.jj.callguard.data.CallRecord
import uk.jj.callguard.data.Line
import uk.jj.callguard.data.Source
import uk.jj.callguard.data.Store
import uk.jj.callguard.logic.CallTracker
import uk.jj.callguard.logic.CallTracker.Companion.IDLE
import uk.jj.callguard.logic.CallTracker.Companion.OFFHOOK
import uk.jj.callguard.logic.CallTracker.Companion.RINGING
import uk.jj.callguard.logic.CallTracker.Event
import uk.jj.callguard.logic.Flags
import uk.jj.callguard.logic.Rules
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Review2Test {

    private fun level(text: String) = Flags.level(listOf(Line(0, 1, text)), emptyList())

    /** Ordinary calls that happen to use a word scammers also use are not called scams. */
    @Test fun ordinaryCallsAreNotScams() {
        val ordinary = listOf(
            "Hello, it's the surgery. Nothing urgent, but the doctor would like to see you about your blood test.",
            "Can you turn the water off at the stopcock right now so it stops leaking?",
            "Just write your password down and I'll sort the printer out on Saturday.",
            "If you'd like to pay over the phone I can take your card details.",
            "The courier left your parcel with me this morning.",
            "We can arrange a refund or another delivery date.",
            "Your accountant here: HMRC say you've got a small tax refund coming.",
            "Did you see the court case about the road? Anyway, see you at bingo.",
        )
        for (t in ordinary) assertTrue(t, level(t) != Flags.Level.SCAM)
        assertEquals(Flags.Level.NONE, level("Hi Mum, are you still coming for Sunday dinner?"))
    }

    @Test fun scamCallsAreScams() {
        val scams = listOf(
            "This is the fraud department. We need to move your money to a safe account.",
            "We've sent you a code, can you read me the code so I can stop the payment?",
            "There is a warrant for your arrest because of unpaid tax.",
            "Go to the shop and buy gift cards, then read me the numbers on the back.",
            "Your computer has a virus. Download AnyDesk so I can fix it.",
            "We'll send a courier to collect your card this afternoon.",
            "It's a guarantee return of fifteen percent, completely risk free.",
            "If the bank asks, tell them it's for building work.",
            // Weaker signs of two kinds together.
            "We've stopped a suspicious payment. Stay on the line and approve it in your banking app.",
            "You've been approved for a loan, you just need to pay an upfront fee.",
        )
        for (t in scams) assertEquals(t, Flags.Level.SCAM, level(t))
    }

    @Test fun ownWordsAlwaysCount() {
        val lines = listOf(Line(0, 1, "This is Barclays calling."))
        assertEquals(Flags.Level.SCAM, Flags.level(lines, listOf("Barclays")))
        assertEquals(Flags.Level.NONE, Flags.level(lines, emptyList()))
    }

    @Test fun strongSignsListedFirst() {
        val hits = Flags.find(listOf(Line(0, 1, "It's urgent, right now, immediately. Move your money to a safe account.")))
        assertEquals("bank", Flags.summary(hits).first().first.key)
    }

    @Test fun noPhraseListedTwice() {
        val all = Flags.groups.flatMap { it.phrases }
        assertEquals(all.toSet().size, all.size)
        all.forEach { assertEquals(it, it.lowercase()) }
    }

    /** A second call ringing during a call doesn't stop or restart the recording, and the end is always seen. */
    @Test fun callWaiting() {
        val t = CallTracker()
        assertEquals(Event.NONE, t.on(IDLE))
        assertEquals(Event.NONE, t.on(RINGING))
        assertEquals(Event.CONNECTED, t.on(OFFHOOK)); assertTrue(t.incoming)
        assertEquals(Event.NONE, t.on(RINGING))       // second call rings
        assertEquals(Event.NONE, t.on(OFFHOOK))       // ...and is answered or turned down
        assertEquals(Event.ENDED, t.on(IDLE))
        // Hanging up while the second call is still ringing, then it stops: still ends.
        assertEquals(Event.CONNECTED, t.on(OFFHOOK)); assertFalse(t.incoming)
        assertEquals(Event.NONE, t.on(RINGING))
        assertEquals(Event.ENDED, t.on(IDLE))
        assertEquals(Event.NONE, t.on(IDLE))
        // A recording left running is stopped at the next idle.
        assertEquals(Event.ENDED, t.on(IDLE, recording = true))
    }

    @Test fun numbersWithBracketedZero() {
        assertEquals("07700900123", Rules.normalise("+44 (0)7700 900123"))
        assertEquals("07700900123", Rules.normalise("+44 7700 900123"))
        assertEquals("07700900123", Rules.normalise("07700 900123"))
        assertTrue(Rules.sameNumber("+44 (0)7700 900123", "07700900123"))
    }

    @Test fun sameCallAcrossRecorders() {
        assertTrue(Keeper.sameCall(1_000_000, 1_030_000, "07700900123", "+447700900123"))
        assertTrue(Keeper.sameCall(1_000_000, 1_030_000, "", "07700900123"))
        assertFalse(Keeper.sameCall(1_000_000, 1_200_000, "07700900123", "07700900123"))
        assertFalse(Keeper.sameCall(1_000_000, 1_010_000, "07700900123", "07700900999"))
    }

    /** Saves from different threads land in the order they were made. */
    @Test fun savesStayInOrder() {
        val dir = Files.createTempDirectory("cg").toFile()
        val f = File(dir, "s.dat")
        val store = Store(f, PlainSealer())
        val threads = (0 until 8).map { k ->
            Thread {
                repeat(25) { i ->
                    val id = k * 1000L + i + 1
                    store.addCall(CallRecord(id = id, time = id, durationMs = 1, number = "", source = Source.BUILTIN, file = "f$id", sha256 = "", size = 0))
                }
            }
        }
        threads.forEach { it.start() }; threads.forEach { it.join() }
        store.flush()
        assertEquals(200, store.calls.value.size)
        assertEquals(200, Store(f, PlainSealer()).calls.value.size)
    }
}
