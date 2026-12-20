// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.capture

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.CallLog
import android.provider.ContactsContract
import uk.jj.callguard.data.Direction
import uk.jj.callguard.logic.Rules
import kotlin.math.abs

/** Reads the phone's call history and contacts to label a recording. Nothing is changed or sent. */
object CallLogs {

    data class Match(val number: String, val name: String, val known: Boolean, val direction: Direction, val start: Long, val durationMs: Long)

    private fun allowed(c: Context, p: String) = c.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED

    /** Finds the call-history entry that best fits a call that started near [around]. */
    fun find(context: Context, around: Long, number: String = "", windowMs: Long = 4 * 60_000L): Match? {
        if (!allowed(context, Manifest.permission.READ_CALL_LOG)) return null
        val rows = runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION),
                "${CallLog.Calls.DATE} BETWEEN ? AND ?", arrayOf((around - windowMs).toString(), (around + windowMs).toString()),
                "${CallLog.Calls.DATE} DESC",
            )?.use { c ->
                val out = ArrayList<Match>()
                while (c.moveToNext()) {
                    val num = c.getString(0).orEmpty()
                    val type = c.getInt(2)
                    val dir = when (type) { CallLog.Calls.OUTGOING_TYPE -> Direction.OUT; CallLog.Calls.INCOMING_TYPE -> Direction.IN; else -> Direction.UNKNOWN }
                    if (type == CallLog.Calls.MISSED_TYPE || type == CallLog.Calls.REJECTED_TYPE || type == CallLog.Calls.BLOCKED_TYPE) continue
                    // Only a saved contact counts as someone known. The call history's own name can come from caller ID
                    // ("Suspected spam", or a spoofed bank's name), which must never stop a stranger's call being kept.
                    val contact = contactName(context, num)
                    out += Match(num, contact.orEmpty(), contact != null, dir, c.getLong(3), c.getLong(4) * 1000)
                }
                out
            }
        }.getOrNull().orEmpty()
        if (rows.isEmpty()) return null
        val byNumber = if (number.isNotBlank()) rows.filter { Rules.sameNumber(it.number, number) } else emptyList()
        return (byNumber.ifEmpty { rows }).minByOrNull { abs(it.start - around) }
    }

    /** The saved contact's name for [number], or null if it isn't in contacts (or contacts can't be read). */
    fun contactName(context: Context, number: String): String? {
        if (number.isBlank() || !allowed(context, Manifest.permission.READ_CONTACTS)) return null
        return runCatching {
            val uri = Uri.withAppendedPath(ContactsContract.PhoneLookup.CONTENT_FILTER_URI, Uri.encode(number))
            context.contentResolver.query(uri, arrayOf(ContactsContract.PhoneLookup.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull()
    }

    /** Looks up a name in contacts (for phone recordings that only carry a name), returning its number if found. */
    fun numberForName(context: Context, name: String): String? {
        if (name.isBlank() || !allowed(context, Manifest.permission.READ_CONTACTS)) return null
        return runCatching {
            context.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                arrayOf(ContactsContract.CommonDataKinds.Phone.NUMBER),
                "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} = ?", arrayOf(name), null,
            )?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
    }
}
