// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.capture

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import uk.jj.callguard.data.RecordRule
import uk.jj.callguard.logic.Rules

/**
 * The call keeper. Android only lets an app record calls from the background through an accessibility
 * service, so this watches for calls starting and ending, starts and stops the recorder, and can press
 * the in-call speaker button. It reads nothing else on screen and types nothing.
 */
class GuardService : AccessibilityService() {

    private val main = Handler(Looper.getMainLooper())
    private var lastState = TelephonyManager.CALL_STATE_IDLE
    private var number = ""
    private var speakerUntil = 0L
    private var callback: Any? = null
    private var numberListener: PhoneStateListener? = null
    private val tracker = uk.jj.callguard.logic.CallTracker()

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        listen()
        Keeper.importAsync(this)
    }

    override fun onDestroy() {
        unlisten()
        if (instance === this) instance = null
        super.onDestroy()
    }

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (System.currentTimeMillis() < speakerUntil) trySpeaker()
    }

    // ---- Call state ------------------------------------------------------------------------

    private fun listen() {
        if (checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED) return
        val tm = getSystemService(TelephonyManager::class.java) ?: return
        runCatching {
            if (Build.VERSION.SDK_INT >= 31) {
                val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
                    override fun onCallStateChanged(state: Int) = changed(state, "")
                }
                tm.registerTelephonyCallback(mainExecutor, cb); callback = cb
                // The newer callback never says who is calling. The older listener still does (with call history
                // permission), so it is used for the number alone: calls from saved contacts are then never recorded.
                runCatching {
                    @Suppress("DEPRECATION")
                    val l = object : PhoneStateListener() {
                        @Deprecated("Deprecated in Java")
                        override fun onCallStateChanged(state: Int, phoneNumber: String?) {
                            // A second call waiting doesn't replace the number of the call being recorded.
                            if (!phoneNumber.isNullOrBlank() && state == TelephonyManager.CALL_STATE_RINGING && !tracker.inCall) number = phoneNumber
                        }
                    }
                    @Suppress("DEPRECATION") tm.listen(l, PhoneStateListener.LISTEN_CALL_STATE); numberListener = l
                }
            } else {
                @Suppress("DEPRECATION")
                val l = object : PhoneStateListener() {
                    @Deprecated("Deprecated in Java")
                    override fun onCallStateChanged(state: Int, phoneNumber: String?) = changed(state, phoneNumber.orEmpty())
                }
                @Suppress("DEPRECATION") tm.listen(l, PhoneStateListener.LISTEN_CALL_STATE); callback = l
            }
        }
    }

    private fun unlisten() {
        val tm = getSystemService(TelephonyManager::class.java) ?: return
        numberListener?.let { l -> runCatching { @Suppress("DEPRECATION") tm.listen(l, PhoneStateListener.LISTEN_NONE) } }
        numberListener = null
        runCatching {
            when (val c = callback) {
                is TelephonyCallback -> if (Build.VERSION.SDK_INT >= 31) tm.unregisterTelephonyCallback(c)
                is PhoneStateListener -> @Suppress("DEPRECATION") tm.listen(c, PhoneStateListener.LISTEN_NONE)
            }
        }
        callback = null
    }

    /** Called again after permissions are granted in the app, in case they weren't there when the service started. */
    fun relisten() { unlisten(); listen() }

    private fun changed(state: Int, phoneNumber: String) {
        // A second call waiting doesn't replace the number of the call being recorded.
        if (phoneNumber.isNotBlank() && !tracker.inCall) number = phoneNumber
        lastState = state
        when (tracker.on(state, CallCapture.recording)) {
            // The number listener can report a moment after the state change.
            uk.jj.callguard.logic.CallTracker.Event.CONNECTED -> { val incoming = tracker.incoming; main.postDelayed({ connected(incoming) }, 400) }
            // Every call has ended, including when the last state was a second call ringing.
            uk.jj.callguard.logic.CallTracker.Event.ENDED -> ended()
            uk.jj.callguard.logic.CallTracker.Event.NONE -> if (state == TelephonyManager.CALL_STATE_IDLE) number = ""
        }
    }

    private fun connected(incoming: Boolean) {
        if (lastState != TelephonyManager.CALL_STATE_OFFHOOK) return   // ended within the short wait
        val s = Keeper.settings(this)
        CallCapture.askedToKeep = false
        if (!s.onboarded || !s.useBuiltIn) return
        // With "numbers not in my contacts", a call from a saved contact is never recorded at all.
        val known = number.isNotBlank() && CallLogs.contactName(this, number) != null
        if (s.rule == RecordRule.UNKNOWN && known) return
        if (Rules.startOnConnect(s.rule)) {
            RecordService.start(this)
            // Speaker on only when the call is one we mean to keep: an incoming stranger, or every call. An outgoing call
            // can't be checked against contacts until it ends, so it is recorded without changing how you hear it.
            val speaker = s.autoSpeaker && (s.rule == RecordRule.ALL || incoming)
            if (CallCapture.start(this, speaker)) { if (speaker) pressSpeaker() }
            else Keeper.problem(this, "The microphone couldn't be opened for the last call. Another app may have been using it, or the phone's microphone access is switched off.")
        } else if (s.rule == RecordRule.MANUAL) {
            getSystemService(NotificationManager::class.java)?.notify(
                CallCapture.NOTICE_ID + 1,
                CallCapture.notice(this, "Tap to keep a copy of this call", "Keep this call" to RecordService.keepIntent(this)),
            )
        }
    }

    private fun ended() {
        val ended = System.currentTimeMillis()
        val callNumber = number
        number = ""
        speakerUntil = 0
        val asked = CallCapture.askedToKeep
        CallCapture.askedToKeep = false
        val live = CallCapture.stop()
        RecordService.stop(this)
        getSystemService(NotificationManager::class.java)?.cancel(CallCapture.NOTICE_ID + 1)
        val ctx = applicationContext
        Thread {
            // Give the phone a moment to write its call history (and its own recording, if it makes one).
            Thread.sleep(2_500)
            if (live != null) runCatching { Keeper.finish(ctx, live, ended, callNumber, asked) }
            val s = Keeper.settings(ctx)
            if (s.usePhoneRecorder || s.folderUri.isNotBlank()) {
                Thread.sleep(3_000); runCatching { Keeper.importPhone(ctx) }
                Thread.sleep(15_000); runCatching { Keeper.importPhone(ctx) }
            }
        }.start()
    }

    // ---- Speaker -------------------------------------------------------------------------

    /** Turns the speaker on for the current call, trying for a few seconds while the call screen appears. */
    fun pressSpeaker() {
        speakerUntil = System.currentTimeMillis() + 8_000
        if (Build.VERSION.SDK_INT < 31) runCatching { speakerOn(getSystemService(AudioManager::class.java)) }
        main.postDelayed({ trySpeaker() }, 600)
        main.postDelayed({ trySpeaker() }, 1_800)
    }

    @Suppress("DEPRECATION")
    private fun speakerOn(am: AudioManager?) { am?.isSpeakerphoneOn = true }

    private fun trySpeaker() {
        val roots = runCatching { windows.mapNotNull { it.root } }.getOrDefault(emptyList()) + listOfNotNull(runCatching { rootInActiveWindow }.getOrNull())
        for (root in roots) {
            val pkg = root.packageName?.toString().orEmpty().lowercase()
            if (!(pkg.contains("incallui") || pkg.contains("dialer") || pkg.contains("telecom") || pkg.contains("phone") || pkg.contains("contacts"))) continue
            val node = findSpeaker(root) ?: continue
            if (speakerAlreadyOn(node)) { speakerUntil = 0; return }
            var target: AccessibilityNodeInfo? = node
            while (target != null && !target.isClickable) target = target.parent
            if (target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true) { speakerUntil = 0; return }
        }
    }

    /** Phones mark the speaker button as on in different ways: checked, selected, or "on" in its label. */
    private fun speakerAlreadyOn(n: AccessibilityNodeInfo): Boolean {
        val state = if (Build.VERSION.SDK_INT >= 30) (n.stateDescription ?: "").toString() else ""
        val label = ((n.contentDescription ?: "").toString() + " " + (n.text ?: "").toString() + " " + state).lowercase()
            .replace("turn on", "").replace("switch on", "").replace("speaker", "")
        return (n.isCheckable && n.isChecked) || n.isSelected || Regex("\\bon\\b").containsMatchIn(label)
    }

    private fun findSpeaker(n: AccessibilityNodeInfo, depth: Int = 0): AccessibilityNodeInfo? {
        if (depth > 30) return null
        val label = ((n.contentDescription ?: "").toString() + " " + (n.text ?: "").toString()).lowercase()
        val id = n.viewIdResourceName.orEmpty().lowercase()
        if (label.contains("speaker") || id.endsWith("speaker") || id.contains("speaker_button") || id.contains("audio_speaker")) return n
        for (i in 0 until n.childCount) {
            val c = n.getChild(i) ?: continue
            findSpeaker(c, depth + 1)?.let { return it }
        }
        return null
    }

    companion object {
        @Volatile var instance: GuardService? = null
            private set

        /** Whether the call keeper is switched on in Accessibility settings. */
        fun enabled(context: Context): Boolean {
            val me = ComponentName(context, GuardService::class.java)
            val list = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
            return list.split(':').any { ComponentName.unflattenFromString(it) == me }
        }
    }
}
