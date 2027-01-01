// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.capture

import uk.jj.callguard.R
import uk.jj.callguard.Shown
import uk.jj.callguard.Str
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
        if (!s.useBuiltIn && !s.usePhoneRecorder) add(Problem(Str.t(R.string.recording_is_switched_off), Str.t(R.string.neither_recorder_is_on_so_no), Fix.PHONE_RECORDER))
        if (missing(s).isNotEmpty()) add(Problem(Str.t(R.string.callguard_needs_your_permission), Str.f(R.string.some_things_callguard_needs_are_switched, missing(s).joinToString { friendly(it) }), Fix.PERMISSIONS))
        if (s.useBuiltIn && !keeperOn) add(Problem(Str.t(R.string.the_call_keeper_is_off), Str.f(R.string.turn_on_in_your_phones_accessibility, Str.phone(R.string.guard_service_label)), Fix.KEEPER))
        if (s.useBuiltIn && s.captureProblem.isNotBlank()) add(Problem(Str.t(if (Shown.oneSide(s.captureProblem)) R.string.only_your_side else R.string.the_last_call_wasnt_recorded_properly), Shown.message(s.captureProblem), Fix.CAPTURE))
        if (s.usePhoneRecorder && !s.useBuiltIn && !s.phoneRecorderConfirmed) add(Problem(Str.t(R.string.phones_call_recording_not_confirmed), Str.t(R.string.switch_on_automatic_call_recording_in), Fix.PHONE_RECORDER))
    }

    fun ok(s: Settings) = problems(s).isEmpty()

    companion object {
        fun friendly(p: String) = when (p) {
            Manifest.permission.RECORD_AUDIO -> Str.t(R.string.perm_microphone)
            Manifest.permission.READ_PHONE_STATE -> Str.t(R.string.perm_phone)
            Manifest.permission.READ_CALL_LOG -> Str.t(R.string.perm_call_history)
            Manifest.permission.READ_CONTACTS -> Str.t(R.string.perm_contacts)
            Manifest.permission.READ_MEDIA_AUDIO, Manifest.permission.READ_EXTERNAL_STORAGE -> Str.t(R.string.perm_music_and_audio)
            Manifest.permission.POST_NOTIFICATIONS -> Str.t(R.string.perm_notifications)
            else -> p.substringAfterLast('.').lowercase()
        }
    }
}
