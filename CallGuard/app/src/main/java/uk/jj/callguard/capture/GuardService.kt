// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.capture

import uk.jj.callguard.R
import uk.jj.callguard.Shown
import uk.jj.callguard.Str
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
import android.telecom.TelecomManager
import android.telephony.PhoneStateListener
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import uk.jj.callguard.data.RecordRule
import uk.jj.callguard.logic.Output
import uk.jj.callguard.logic.Rules
import uk.jj.callguard.logic.SpeakerButton
import uk.jj.callguard.logic.SpeakerPress
import uk.jj.callguard.logic.SpeakerRule

/**
 * The call keeper. Android only lets an app record calls from the background through an accessibility
 * service, so this watches for calls starting and ending, starts and stops the recorder, and can press
 * the in-call speaker button. It reads nothing else on screen and types nothing.
 */
class GuardService : AccessibilityService() {

    private val main = Handler(Looper.getMainLooper())
    private var lastState = TelephonyManager.CALL_STATE_IDLE
    private var number = ""
    private val press = SpeakerPress()
    private var lookedAt = 0L
    private var broughtUp = false
    /** A number was rung that the phone hasn't named yet, so the speaker is waiting to hear who it is. */
    private var awaitingNumber = false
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
        if (press.active && System.currentTimeMillis() - lookedAt > 250) lookAtSpeaker()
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
                            if (phoneNumber.isNullOrBlank()) return
                            // A second call waiting doesn't replace the number of the call being recorded.
                            if (state == TelephonyManager.CALL_STATE_RINGING && !tracker.inCall) number = phoneNumber
                            // A call the person makes is only named once it is being dialled.
                            if (state == TelephonyManager.CALL_STATE_OFFHOOK && number.isBlank() && !tracker.incoming) {
                                number = phoneNumber
                                if (awaitingNumber) speakerIfWanted()
                            }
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
            uk.jj.callguard.logic.CallTracker.Event.CONNECTED -> main.postDelayed({ connected() }, 400)
            // Every call has ended, including when the last state was a second call ringing.
            uk.jj.callguard.logic.CallTracker.Event.ENDED -> ended()
            uk.jj.callguard.logic.CallTracker.Event.NONE -> if (state == TelephonyManager.CALL_STATE_IDLE) number = ""
        }
    }

    private fun connected() {
        if (lastState != TelephonyManager.CALL_STATE_OFFHOOK) return   // ended within the short wait
        val s = Keeper.settings(this)
        CallCapture.askedToKeep = false
        if (!s.onboarded || !s.useBuiltIn) return
        // With "numbers not in my contacts", a call from a saved contact is never recorded at all.
        // The same goes for a call made to one.
        if (s.rule == RecordRule.UNKNOWN && known()) return
        if (Rules.startOnConnect(s.rule)) {
            RecordService.start(this)
            if (CallCapture.start(this)) speakerIfWanted() else Keeper.problem(this, Shown.MIC_BUSY)
        } else if (s.rule == RecordRule.MANUAL) {
            getSystemService(NotificationManager::class.java)?.notify(
                CallCapture.NOTICE_ID + 1,
                CallCapture.notice(this, Str.t(R.string.tap_to_keep_a_copy_of), Str.t(R.string.keep_this_call) to RecordService.keepIntent(this)),
            )
        }
    }

    private fun ended() {
        val ended = System.currentTimeMillis()
        val callNumber = number
        number = ""
        press.stop(); awaitingNumber = false
        main.removeCallbacks(looker); main.removeCallbacks(nameless)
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

    private fun known() = number.isNotBlank() && CallLogs.contactName(this, number) != null

    /** Turns the speaker on if the call being recorded is one CallGuard means to keep. */
    fun speakerIfWanted(waited: Boolean = false) {
        main.removeCallbacks(nameless)
        val live = CallCapture.live ?: return
        val s = Keeper.settings(this)
        val incoming = tracker.incoming
        when (SpeakerRule.want(s.autoSpeaker, s.rule, incoming, number, known(), Sound.emergency(this, number), waited)) {
            SpeakerRule.Want.YES -> { awaitingNumber = false; live.wanted = true; pressSpeaker() }
            SpeakerRule.Want.NO -> { awaitingNumber = false; live.wanted = false }
            // If the phone never says who was rung, the call stays as it is and is marked as maybe one-sided.
            SpeakerRule.Want.WHEN_KNOWN -> { awaitingNumber = true; live.wanted = true; if (!waited) main.postDelayed(nameless, 2_500) }
        }
    }

    /** The phone has had long enough to say which number was rung. */
    private val nameless = Runnable { if (awaitingNumber) speakerIfWanted(waited = true) }

    /** Starts turning the speaker on: presses the button, checks the speaker came on, and tries again if it didn't. */
    private fun pressSpeaker() {
        press.begin(System.currentTimeMillis()); broughtUp = false
        @Suppress("DEPRECATION")
        if (Build.VERSION.SDK_INT < 31) runCatching { getSystemService(AudioManager::class.java)?.isSpeakerphoneOn = true }
        main.removeCallbacks(looker)
        main.postDelayed(looker, 600)
    }

    private val looker = object : Runnable {
        override fun run() {
            if (!press.active) return
            lookAtSpeaker()
            if (press.active) main.postDelayed(this, if (press.age(System.currentTimeMillis()) < 10_000) 700 else 2_000)
        }
    }

    private fun lookAtSpeaker() {
        val now = System.currentTimeMillis()
        lookedAt = now
        val node = speakerButton()
        val output = Sound.output(this)
        val button = node?.let { SpeakerButton.state(words(it), it.isCheckable, it.isChecked, it.isSelected) }
        when (press.step(now, output, button)) {
            SpeakerPress.Step.PRESS -> { click(node); press.pressed(System.currentTimeMillis()) }
            // The button says on but the phone says the sound is at the ear: one of them is wrong, so claim nothing.
            SpeakerPress.Step.DONE -> if (press.cameOn && output != Output.SPEAKER) CallCapture.live?.cantTell = true
            SpeakerPress.Step.WAIT ->
                // Answered from a pop-up or another app, so there is no button to press yet: ask Android to show the call screen, once.
                if (node == null && output != Output.SPEAKER && !broughtUp && press.age(now) > 1_200) {
                    broughtUp = true
                    runCatching { getSystemService(TelecomManager::class.java)?.showInCallScreen(false) }
                }
        }
    }

    private fun click(node: AccessibilityNodeInfo?): Boolean {
        var target = node
        while (target != null && !target.isClickable) target = target.parent
        return target?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
    }

    /** The speaker button on the phone's own call screen, if it is showing. No other app's screen is looked at. */
    private fun speakerButton(): AccessibilityNodeInfo? {
        val phoneApp = runCatching { getSystemService(TelecomManager::class.java)?.defaultDialerPackage }.getOrNull().orEmpty().lowercase()
        val roots = runCatching { windows.mapNotNull { it.root } }.getOrDefault(emptyList()) + listOfNotNull(runCatching { rootInActiveWindow }.getOrNull())
        for (root in roots) {
            val pkg = root.packageName?.toString().orEmpty().lowercase()
            if (!(pkg == phoneApp || pkg.contains("incallui") || pkg.contains("dialer") || pkg.contains("telecom") || pkg.contains("phone") || pkg.contains("contacts"))) continue
            findSpeaker(root)?.let { return it }
        }
        return null
    }

    private fun words(n: AccessibilityNodeInfo): String =
        listOf(n.contentDescription, n.text, if (Build.VERSION.SDK_INT >= 30) n.stateDescription else null).joinToString(" ") { (it ?: "").toString() }

    private fun findSpeaker(n: AccessibilityNodeInfo, depth: Int = 0): AccessibilityNodeInfo? {
        if (depth > 30) return null
        if (SpeakerButton.matches("${n.contentDescription ?: ""} ${n.text ?: ""}", n.viewIdResourceName.orEmpty())) return n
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
