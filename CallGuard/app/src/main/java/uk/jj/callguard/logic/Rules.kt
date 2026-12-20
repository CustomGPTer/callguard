// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.logic

import uk.jj.callguard.data.RecordRule
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** Plain decisions, kept apart from Android so they can be tested. */
object Rules {

    /** Whether a finished call should be kept, once we know who it was with. */
    fun keep(rule: RecordRule, known: Boolean, askedToKeep: Boolean): Boolean = when (rule) {
        RecordRule.ALL -> true
        RecordRule.UNKNOWN -> !known || askedToKeep
        RecordRule.MANUAL -> askedToKeep
    }

    /** Whether CallGuard's own recorder should start when a call connects. With "numbers not in contacts" it records every call and throws away known ones at the end, because Android doesn't say who is calling until afterwards. */
    fun startOnConnect(rule: RecordRule): Boolean = rule != RecordRule.MANUAL

    /** Calls shorter than this are dropped: usually a hang-up or an accidental tap. */
    const val MIN_CALL_MS = 3_000L

    /** Turns "07700 900123", "+44 7700 900123" and "447700900123" into one form for comparing. */
    fun normalise(number: String): String {
        val digits = number.filter { it.isDigit() || it == '+' }
        val uk = when {
            digits.startsWith("+44") -> digits.drop(3)
            digits.startsWith("0044") -> digits.drop(4)
            digits.startsWith("44") && digits.length == 12 -> digits.drop(2)
            else -> return digits
        }
        // "+44 (0)7700 900123" carries the 0 as well.
        return "0" + uk.removePrefix("0")
    }

    fun sameNumber(a: String, b: String): Boolean {
        val x = normalise(a); val y = normalise(b)
        if (x.isEmpty() || y.isEmpty()) return false
        return x == y || (x.length >= 9 && y.length >= 9 && x.takeLast(9) == y.takeLast(9))
    }
}

/** What can be read from a call recording's file name. */
data class NameInfo(val who: String, val number: String, val time: Long?)

/**
 * Reads the person and time out of the file names phones give their call recordings:
 * Samsung "Call recording Mum_241204_113522.m4a" (and older "07700900123_241204_113522.m4a"),
 * Xiaomi "Mum(07700900123)_20241204113522.mp3", and others with a date and time in them.
 */
object FileNames {
    private val AUDIO = Regex("\\.(m4a|mp3|amr|3gp|aac|wav|ogg|opus|awb|mp4)$", RegexOption.IGNORE_CASE)
    private val samsung = Regex("^(?:Call recording )?(.+?)_(\\d{6})_(\\d{6})$")
    private val xiaomi = Regex("^(.*?)\\(([+\\d\\s]+)\\)_(\\d{14})$")
    private val stamp14 = Regex("(\\d{8})[_-]?(\\d{6})")

    fun isAudio(name: String) = AUDIO.containsMatchIn(name)

    fun parse(fileName: String, zone: ZoneId = ZoneId.systemDefault()): NameInfo {
        val base = fileName.replace(AUDIO, "")
        samsung.find(base)?.let { m ->
            val who = m.groupValues[1].trim()
            val t = time("20" + m.groupValues[2] + m.groupValues[3], zone)
            return NameInfo(who, if (looksLikeNumber(who)) who.filter { it.isDigit() || it == '+' } else "", t)
        }
        xiaomi.find(base)?.let { m ->
            val num = m.groupValues[2].filter { it.isDigit() || it == '+' }
            return NameInfo(m.groupValues[1].trim().ifBlank { num }, num, time(m.groupValues[3], zone))
        }
        stamp14.find(base)?.let { m ->
            val rest = base.replace(m.value, "").trim(' ', '_', '-').removePrefix("Call recording").trim(' ', '_', '-')
            return NameInfo(rest, if (looksLikeNumber(rest)) rest.filter { it.isDigit() || it == '+' } else "", time(m.groupValues[1] + m.groupValues[2], zone))
        }
        val who = base.removePrefix("Call recording").trim(' ', '_', '-')
        return NameInfo(who, if (looksLikeNumber(who)) who.filter { it.isDigit() || it == '+' } else "", null)
    }

    fun looksLikeNumber(s: String): Boolean {
        val d = s.count { it.isDigit() }
        return d >= 5 && s.all { it.isDigit() || it in "+ ()-" }
    }

    private fun time(yyyyMMddHHmmss: String, zone: ZoneId): Long? = runCatching {
        LocalDateTime.parse(yyyyMMddHHmmss, DateTimeFormatter.ofPattern("yyyyMMddHHmmss")).atZone(zone).toInstant().toEpochMilli()
    }.getOrNull()
}

/**
 * Follows the phone's call state (idle 0, ringing 1, off-hook 2) and says when a call starts and when every call has
 * ended. A second call ringing while on a call, and the phone going back to off-hook after it, belong to the same call.
 */
class CallTracker {
    enum class Event { NONE, CONNECTED, ENDED }

    var inCall = false
        private set
    /** Whether the call that connected rang first (so it's incoming). */
    var incoming = false
        private set
    private var ringing = false

    fun on(state: Int, recording: Boolean = false): Event = when (state) {
        RINGING -> { if (!inCall) ringing = true; Event.NONE }
        OFFHOOK -> if (!inCall) { inCall = true; incoming = ringing; Event.CONNECTED } else Event.NONE
        IDLE -> {
            ringing = false
            if (inCall || recording) { inCall = false; Event.ENDED } else Event.NONE
        }
        else -> Event.NONE
    }

    companion object { const val IDLE = 0; const val RINGING = 1; const val OFFHOOK = 2 }
}
