// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.capture

import android.Manifest
import android.os.Build
import uk.jj.callguard.data.Settings

/** Something stopping CallGuard from keeping calls, and how to put it right. */
data class Problem(val title: String, val detail: String, val fix: Fix)

enum class Fix { PERMISSIONS, KEEPER, PHONE_RECORDER, CAPTURE }

/** What the phone currently allows. Read fresh each time the app comes to the front. */
data class Health(
    val granted: Set<String> = emptySet(),
    val keeperOn: Boolean = false,
    val sdk: Int = Build.VERSION.SDK_INT,
) {
    fun needed(s: Settings): List<String> = buildList {
        if (s.useBuiltIn) { add(Manifest.permission.RECORD_AUDIO); add(Manifest.permission.READ_PHONE_STATE) }
        add(Manifest.permission.READ_CALL_LOG)
        add(Manifest.permission.READ_CONTACTS)
        if (s.usePhoneRecorder) add(if (sdk >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE)
        if (sdk >= 33) add(Manifest.permission.POST_NOTIFICATIONS)
    }

    /** Notifications are optional, except with "only when I ask" on CallGuard's recorder: the Keep button lives in one. */
    fun missing(s: Settings) = needed(s).filter { it !in granted && (it != Manifest.permission.POST_NOTIFICATIONS || (s.useBuiltIn && s.rule == uk.jj.callguard.data.RecordRule.MANUAL)) }

    fun problems(s: Settings): List<Problem> = buildList {
        if (!s.useBuiltIn && !s.usePhoneRecorder) add(Problem("Recording is switched off", "Neither recorder is on, so no calls are being kept.", Fix.PHONE_RECORDER))
        if (missing(s).isNotEmpty()) add(Problem("CallGuard needs your permission", "Some things CallGuard needs are switched off: ${missing(s).joinToString { friendly(it) }}.", Fix.PERMISSIONS))
        if (s.useBuiltIn && !keeperOn) add(Problem("The call keeper is off", "Turn on \"CallGuard call keeper\" in your phone's Accessibility settings so calls can be recorded.", Fix.KEEPER))
        if (s.useBuiltIn && s.captureProblem.isNotBlank()) add(Problem("The last call wasn't recorded properly", s.captureProblem, Fix.CAPTURE))
        if (s.usePhoneRecorder && !s.useBuiltIn && !s.phoneRecorderConfirmed) add(Problem("Phone's call recording not confirmed", "Switch on automatic call recording in your Phone app, then tick that it's done.", Fix.PHONE_RECORDER))
    }

    fun ok(s: Settings) = problems(s).isEmpty()

    companion object {
        fun friendly(p: String) = when (p) {
            Manifest.permission.RECORD_AUDIO -> "microphone"
            Manifest.permission.READ_PHONE_STATE -> "phone"
            Manifest.permission.READ_CALL_LOG -> "call history"
            Manifest.permission.READ_CONTACTS -> "contacts"
            Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_EXTERNAL_STORAGE -> "music and audio"
            Manifest.permission.POST_NOTIFICATIONS -> "notifications"
            else -> p.substringAfterLast('.').lowercase()
        }
    }
}
