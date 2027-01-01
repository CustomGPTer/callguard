// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.capture

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.telephony.TelephonyManager
import uk.jj.callguard.logic.Output
import uk.jj.callguard.logic.Rules

/** Asks the phone where a call's sound is going. Nothing is changed. */
object Sound {

    fun output(context: Context): Output = runCatching {
        val am = context.getSystemService(AudioManager::class.java) ?: return Output.UNKNOWN
        @Suppress("DEPRECATION")
        when {
            am.isSpeakerphoneOn -> Output.SPEAKER
            Build.VERSION.SDK_INT >= 31 -> of(am.communicationDevice?.type)
            am.isBluetoothScoOn || am.isWiredHeadsetOn -> Output.HEADSET
            else -> Output.EARPIECE
        }
    }.getOrDefault(Output.UNKNOWN)

    private fun of(type: Int?): Output = when (type) {
        null, AudioDeviceInfo.TYPE_UNKNOWN -> Output.UNKNOWN
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE -> Output.SPEAKER
        AudioDeviceInfo.TYPE_BUILTIN_EARPIECE -> Output.EARPIECE
        else -> Output.HEADSET
    }

    private val urgent = setOf("999", "112", "911", "000")

    /** 999, 112 and whatever else the phone counts as an emergency number where it is. */
    fun emergency(context: Context, number: String): Boolean {
        if (number.isBlank()) return false
        if (Rules.normalise(number) in urgent) return true
        return runCatching { context.getSystemService(TelephonyManager::class.java)?.isEmergencyNumber(number) == true }.getOrDefault(false)
    }
}
