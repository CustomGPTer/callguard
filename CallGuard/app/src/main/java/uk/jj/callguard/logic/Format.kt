// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.logic

import uk.jj.callguard.R
import uk.jj.callguard.Str
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Format {
    /** Dates the way the language being shown writes them; British for English. */
    private fun pattern(id: Int) = DateTimeFormatter.ofPattern(Str.t(id), Str.locale())

    fun duration(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return when {
            h > 0 -> Str.f(R.string.hours_minutes, h, m)
            m > 0 -> Str.f(R.string.min_sec, m, sec)
            else -> Str.f(R.string.sec, sec)
        }
    }

    /** 1:05 style, for the player. */
    fun clockTime(ms: Long): String {
        val s = (ms / 1000).coerceAtLeast(0)
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }

    fun time(t: Long, zone: ZoneId = ZoneId.systemDefault()): String = pattern(R.string.date_clock).format(Instant.ofEpochMilli(t).atZone(zone)).replace("AM", "am").replace("PM", "pm")

    /** "Today", "Yesterday", or the day and date. */
    fun dayName(t: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
        val d = Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when (d) {
            today -> Str.t(R.string.today)
            today.minusDays(1) -> Str.t(R.string.yesterday)
            else -> pattern(if (d.year == today.year) R.string.date_day else R.string.date_day_year).format(d)
        }
    }

    fun whenText(t: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()) = Str.f(R.string.day_and_time, dayName(t, now, zone), time(t, zone))

    /** Precise, for evidence: "4 December 2026 at 11:35:22 (GMT)". */
    fun exact(t: Long, zone: ZoneId = ZoneId.systemDefault()): String {
        val z = Instant.ofEpochMilli(t).atZone(zone)
        return pattern(R.string.date_exact).format(z) + " (" + z.zone.rules.getOffset(z.toInstant()).let { if (it.totalSeconds == 0) "GMT" else "UTC$it" } + ")"
    }

    fun size(bytes: Long): String = when {
        bytes >= 1_000_000_000 -> Str.f(R.string.size_gb, oneDecimal(bytes / 1e9))
        bytes >= 1_000_000 -> Str.f(R.string.size_mb, oneDecimal(bytes / 1e6))
        bytes >= 1_000 -> Str.f(R.string.size_kb, bytes / 1000)
        else -> Str.f(R.string.bytes, bytes)
    }

    private fun oneDecimal(v: Double) = String.format(Str.locale(), "%.1f", v)

    /** Groups a UK number for reading: 07700 900123, 0161 496 0000, 020 7946 0000. */
    fun number(n: String): String {
        val d = Rules.normalise(n)
        if (d.isEmpty()) return Str.t(R.string.hidden_number)
        if (!d.startsWith("0") || d.length != 11) return n
        return when {
            d.startsWith("07") -> d.substring(0, 5) + " " + d.substring(5)
            d.startsWith("02") -> d.substring(0, 3) + " " + d.substring(3, 7) + " " + d.substring(7)
            d.startsWith("03") || d.startsWith("08") || d.startsWith("011") || d[3] == '1' -> d.substring(0, 4) + " " + d.substring(4, 7) + " " + d.substring(7)
            else -> d.substring(0, 5) + " " + d.substring(5)
        }
    }

    /** Fingerprint split into blocks of eight so it can be read out or compared by eye. */
    fun fingerprint(sha: String): String = sha.chunked(8).joinToString(" ")

    fun sameDay(a: Long, b: Long, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        Instant.ofEpochMilli(a).atZone(zone).toLocalDate() == Instant.ofEpochMilli(b).atZone(zone).toLocalDate()
}
