// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard

import uk.jj.callguard.logic.Heard

/**
 * Wording that is saved with a call or a setting. It is saved in English, as it always has been, so calls kept by
 * earlier versions, backups and evidence packs all read the same; it goes into the chosen language only on screen.
 */
object Shown {
    const val CHOSEN_FOLDER = "Chosen folder"
    const val FOLDER_LOST = "CallGuard can no longer reach that folder. Please choose it again."
    const val AUTO_FAILED = "The automatic backup couldn't be saved. Please check the folder."
    const val MIC_BUSY = "The microphone couldn't be opened for the last call. Another app may have been using it, or the phone's microphone access is switched off."
    const val SILENCE = "The last call was recorded as silence. The phone may be blocking the microphone during calls, or its microphone access may be switched off in the quick settings."
    const val SAMSUNG = "Samsung call recorder"
    const val PHONE = "Phone's call recorder"
    const val FROM = "From "
    const val SILENT = " (silent)"
    const val ONE_SIDE = "Only your side may have been recorded: the speaker was off during the last call."
    const val ONE_SIDE_HEADSET = "Only your side may have been recorded: the last call went through earphones, a headset or Bluetooth."
    private const val ON = ", speaker on"
    private const val OFF = ", speaker off"
    private const val PART = ", speaker on for part of the call"
    private const val HEADSET = ", earphones or Bluetooth"

    /** How a call was captured, from where its sound really went. */
    fun captured(label: String, heard: Heard): String = label + when (heard) {
        Heard.ON -> ON; Heard.OFF -> OFF; Heard.PART -> PART; Heard.HEADSET -> HEADSET; Heard.UNKNOWN -> ""
    }

    /** Where a kept call's sound went, read back from how it was captured. */
    fun heard(capture: String): Heard = capture.removeSuffix(SILENT).let {
        when { it.endsWith(ON) -> Heard.ON; it.endsWith(OFF) -> Heard.OFF; it.endsWith(PART) -> Heard.PART; it.endsWith(HEADSET) -> Heard.HEADSET; else -> Heard.UNKNOWN }
    }

    /** Whether a saved notice says only one side of the call may have been recorded. */
    fun oneSide(saved: String) = saved == ONE_SIDE || saved == ONE_SIDE_HEADSET

    /** What to say on a kept call that may only have one side, or null if it should have both. */
    fun sideNote(capture: String): String? = when (heard(capture)) {
        Heard.OFF -> Str.t(R.string.this_call_speaker_off)
        Heard.HEADSET -> Str.t(R.string.this_call_headset)
        Heard.PART -> Str.t(R.string.this_call_speaker_part)
        else -> null
    }

    /** A folder's own name, or the name used when the phone didn't give one. */
    fun folder(name: String): String = if (name.equals(CHOSEN_FOLDER, ignoreCase = true)) Str.t(R.string.chosen_folder) else name

    /** A saved notice about a problem. */
    fun message(saved: String): String = when (saved) {
        FOLDER_LOST -> Str.t(R.string.folder_lost)
        AUTO_FAILED -> Str.t(R.string.auto_backup_failed)
        MIC_BUSY -> Str.t(R.string.mic_busy)
        SILENCE -> Str.t(R.string.recorded_as_silence)
        ONE_SIDE -> Str.t(R.string.last_call_speaker_off)
        ONE_SIDE_HEADSET -> Str.t(R.string.last_call_headset)
        else -> saved
    }

    /** How a call was captured, such as "Phone voice, speaker on (silent)". */
    fun capture(saved: String): String = when {
        saved.endsWith(SILENT) -> Str.f(R.string.capture_silent, capture(saved.removeSuffix(SILENT)))
        saved == "Phone voice" -> Str.t(R.string.capture_voice)
        saved == "Phone voice, speaker on" -> Str.t(R.string.capture_voice_speaker)
        saved == "Phone voice, speaker off" -> Str.t(R.string.capture_voice_off)
        saved == "Phone voice, speaker on for part of the call" -> Str.t(R.string.capture_voice_part)
        saved == "Phone voice, earphones or Bluetooth" -> Str.t(R.string.capture_voice_headset)
        saved == "Phone microphone" -> Str.t(R.string.capture_microphone)
        saved == "Phone microphone, speaker on" -> Str.t(R.string.capture_microphone_speaker)
        saved == "Phone microphone, speaker off" -> Str.t(R.string.capture_microphone_off)
        saved == "Phone microphone, speaker on for part of the call" -> Str.t(R.string.capture_microphone_part)
        saved == "Phone microphone, earphones or Bluetooth" -> Str.t(R.string.capture_microphone_headset)
        saved == SAMSUNG -> Str.t(R.string.samsung_call_recorder)
        saved == PHONE -> Str.t(R.string.phones_call_recorder)
        saved.startsWith(FROM) -> Str.f(R.string.from_folder, folder(saved.removePrefix(FROM)))
        else -> saved
    }
}
