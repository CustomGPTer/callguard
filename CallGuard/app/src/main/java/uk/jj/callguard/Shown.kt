// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard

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

    /** A folder's own name, or the name used when the phone didn't give one. */
    fun folder(name: String): String = if (name.equals(CHOSEN_FOLDER, ignoreCase = true)) Str.t(R.string.chosen_folder) else name

    /** A saved notice about a problem. */
    fun message(saved: String): String = when (saved) {
        FOLDER_LOST -> Str.t(R.string.folder_lost)
        AUTO_FAILED -> Str.t(R.string.auto_backup_failed)
        MIC_BUSY -> Str.t(R.string.mic_busy)
        SILENCE -> Str.t(R.string.recorded_as_silence)
        else -> saved
    }

    /** How a call was captured, such as "Phone voice, speaker on (silent)". */
    fun capture(saved: String): String = when {
        saved.endsWith(SILENT) -> Str.f(R.string.capture_silent, capture(saved.removeSuffix(SILENT)))
        saved == "Phone voice" -> Str.t(R.string.capture_voice)
        saved == "Phone voice, speaker on" -> Str.t(R.string.capture_voice_speaker)
        saved == "Phone microphone" -> Str.t(R.string.capture_microphone)
        saved == "Phone microphone, speaker on" -> Str.t(R.string.capture_microphone_speaker)
        saved == SAMSUNG -> Str.t(R.string.samsung_call_recorder)
        saved == PHONE -> Str.t(R.string.phones_call_recorder)
        saved.startsWith(FROM) -> Str.f(R.string.from_folder, folder(saved.removePrefix(FROM)))
        else -> saved
    }
}
