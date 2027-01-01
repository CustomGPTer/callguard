// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.logic

import uk.jj.callguard.data.RecordRule

/** Where the caller's voice is coming out of the phone. The microphone only hears it from the speaker. */
enum class Output { SPEAKER, EARPIECE, HEADSET, UNKNOWN }

/** What the speaker button on the call screen says about itself. */
enum class ButtonState { ON, OFF, UNSAID }

/** Finds and reads the speaker button, going by its name on the phone's call screen in the languages CallGuard has and a few more. */
object SpeakerButton {
    private val names = listOf(
        "speaker", "lautsprecher", "haut-parleur", "haut parleur", "altavoz", "bocina", "manos libres",
        "altoparlante", "vivavoce", "viva-voz", "viva voz", "alto-falante", "alto falante", "altifalante",
        "громкая связь", "громкую связь", "громкой связ", "динамик", "динамік", "гучномов", "hoparlör", "स्पीकर", "pengeras suara", "扬声器", "免提", "擴音", "喇叭",
        "głośnik", "głośnomów", "luidspreker",
    )

    /** [id] is the button's own name inside the phone app, which stays in English whatever the language. */
    fun matches(label: String, id: String): Boolean {
        val l = label.lowercase()
        return names.any { it in l } || "speaker" in id.substringAfterLast('/').lowercase()
    }

    /** Phones mark the button as on in different ways: checked, selected, or "on" in its label. */
    fun state(label: String, checkable: Boolean, checked: Boolean, selected: Boolean): ButtonState {
        if ((checkable && checked) || selected) return ButtonState.ON
        val l = label.lowercase()
        // "Turn off speaker" is what the button will do, so the speaker is on now, and the other way round.
        if ("turn off" in l || "switch off" in l) return ButtonState.ON
        if ("turn on" in l || "switch on" in l) return ButtonState.OFF
        if (Regex("\\bon\\b").containsMatchIn(l)) return ButtonState.ON
        if (checkable || Regex("\\boff\\b").containsMatchIn(l)) return ButtonState.OFF
        return ButtonState.UNSAID
    }
}

/**
 * Decides when to press the speaker button. It presses once, looks at whether the speaker really came on, and tries
 * again if it didn't, waiting longer each time. Once the speaker has been on, it is left alone: if it goes off after that, the person did it.
 */
class SpeakerPress {
    enum class Step { WAIT, PRESS, DONE }

    var active = false
        private set
    /** The speaker was seen on. */
    var cameOn = false
        private set
    private var startedAt = 0L
    private var pressedAt = 0L
    private var presses = 0
    private var onSince = 0L

    fun begin(now: Long) { active = true; cameOn = false; startedAt = now; pressedAt = 0; presses = 0; onSince = 0 }
    fun stop() { active = false }
    fun age(now: Long) = now - startedAt
    /** Call after every press, even one the phone didn't confirm: a busy phone can still act on it late. */
    fun pressed(now: Long) { presses++; pressedAt = now }

    /** [button] is null when the call screen, or its speaker button, isn't showing. */
    fun step(now: Long, output: Output, button: ButtonState?): Step {
        if (!active) return Step.DONE
        if (output == Output.SPEAKER || button == ButtonState.ON) {
            // On, and still on a moment later, so the phone hasn't put it back.
            if (onSince == 0L) onSince = now
            // After more than one press, a late one could still switch it off again, so watch for longer.
            if (now - onSince < if (presses < 2) SETTLE else SETTLE_LONG) return Step.WAIT
            cameOn = true; active = false
            return Step.DONE
        }
        onSince = 0
        if (now - startedAt > GIVE_UP) { active = false; return Step.DONE }
        // A slow phone can take seconds to act on a press. Pressing again too soon would switch it back off.
        if (presses > 0 && now - pressedAt < PAUSES[(presses - 1).coerceAtMost(PAUSES.lastIndex)]) return Step.WAIT
        if (button == null) return Step.WAIT
        if (presses == 0) return Step.PRESS
        // Pressed, and the sound is still on earphones or Bluetooth: the person chose that, so don't fight it.
        // Or nothing says it's off: pressing again could switch it off.
        if (output == Output.HEADSET || presses >= MOST || (button != ButtonState.OFF && output != Output.EARPIECE)) { active = false; return Step.DONE }
        return Step.PRESS
    }

    companion object {
        const val SETTLE = 1_500L
        /** A speaker coming on by itself much later would startle someone with the phone at their ear. */
        const val GIVE_UP = 60_000L
        const val MOST = 5
        const val SETTLE_LONG = 4_000L
        /** How long to wait after the first press, the second and so on before pressing again. */
        private val PAUSES = longArrayOf(2_500, 4_000, 6_000, 8_000)
    }
}

/** How much of a call came out of the speaker. */
enum class Heard { ON, PART, OFF, HEADSET, UNKNOWN }

/** Counts where the sound was going, looked at every second or so during a call. */
class SpeakerTally {
    private val seen = ArrayList<Pair<Long, Output>>()

    @Synchronized fun add(sinceStart: Long, output: Output) { if (output != Output.UNKNOWN) seen += sinceStart to output }

    /** The first few seconds don't count against a longer call: the speaker takes a moment to come on. */
    @Synchronized fun result(): Heard {
        if (seen.isEmpty()) return Heard.UNKNOWN
        val counted = seen.filter { it.first >= GRACE }.ifEmpty { seen.takeLast(1) }.map { it.second }
        val on = counted.count { it == Output.SPEAKER }
        return when {
            on >= counted.size * 0.9 -> Heard.ON
            on > counted.size * 0.1 -> Heard.PART
            counted.count { it == Output.HEADSET } * 2 >= counted.size -> Heard.HEADSET
            else -> Heard.OFF
        }
    }

    companion object { const val GRACE = 6_000L }
}

/** Whether to turn the speaker on for a call. */
object SpeakerRule {
    enum class Want { YES, NO, WHEN_KNOWN }

    /**
     * Calls that are going to be kept go on the speaker. With "numbers not in my contacts" that is any caller who isn't a
     * saved contact, and any number rung that isn't one. Until the phone says which number was rung, the answer is to wait:
     * it could be family, or 999. [waited] is for a phone that never says: then only "every call" goes on the speaker.
     */
    fun want(auto: Boolean, rule: RecordRule, incoming: Boolean, number: String, known: Boolean, emergency: Boolean, waited: Boolean = false): Want = when {
        !auto || emergency -> Want.NO
        rule == RecordRule.MANUAL -> Want.YES
        !incoming && number.isBlank() && !(waited && rule == RecordRule.ALL) -> Want.WHEN_KNOWN
        rule == RecordRule.ALL -> Want.YES
        known -> Want.NO
        else -> Want.YES
    }
}
