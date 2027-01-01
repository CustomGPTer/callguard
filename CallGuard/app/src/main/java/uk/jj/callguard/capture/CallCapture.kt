// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.capture

import uk.jj.callguard.Shown
import uk.jj.callguard.Str
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.MediaRecorder
import android.os.Build
import android.os.IBinder
import uk.jj.callguard.R
import uk.jj.callguard.logic.Heard
import uk.jj.callguard.logic.SpeakerTally
import java.io.File

/**
 * CallGuard's own recorder. Records the call through the microphone (the speaker is turned on
 * at the start so the caller is caught clearly). No sound is played and no tone is added, so the
 * person on the other end hears nothing different.
 */
object CallCapture {

    data class Live(val file: File, val started: Long, val label: String, val recorder: MediaRecorder) {
        /** Loudest level seen while recording (0 means the phone gave CallGuard silence). */
        @Volatile var peak = 0
        val silent: Boolean get() = peak == 0
        /** Where the caller's voice was coming out, looked at all through the call. */
        val tally = SpeakerTally()
        /** CallGuard meant this call to be on the speaker. */
        @Volatile var wanted = false
        /** This phone's answers about the speaker don't add up, so nothing is said about it. */
        @Volatile var cantTell = false
        val heard: Heard get() = if (cantTell) Heard.UNKNOWN else tally.result()
        /** How the call was captured, from what really happened, such as "Phone voice, speaker on". */
        val capture: String get() = Shown.captured(label, heard) + if (silent) Shown.SILENT else ""
    }

    private val ticker = android.os.Handler(android.os.Looper.getMainLooper())
    private val sample = object : Runnable {
        override fun run() {
            val l = live ?: return
            runCatching { l.peak = maxOf(l.peak, l.recorder.maxAmplitude) }
            app?.let { l.tally.add(System.currentTimeMillis() - l.started, Sound.output(it)) }
            ticker.postDelayed(this, 1_500)
        }
    }

    private var app: Context? = null

    @Volatile var live: Live? = null
        private set
    /** The person tapped "Keep this call" during the current call. */
    @Volatile var askedToKeep = false

    val recording: Boolean get() = live != null

    /** Starts recording. Tries the sources that pick up both voices best first. Returns false if the microphone couldn't be opened. */
    @Synchronized
    fun start(context: Context): Boolean {
        if (live != null) return true
        app = context.applicationContext
        val dir = File(context.filesDir, "capture").apply { mkdirs() }
        val f = File(dir, "call-${System.currentTimeMillis()}.m4a")
        val sources = listOf(MediaRecorder.AudioSource.VOICE_RECOGNITION to "voice", MediaRecorder.AudioSource.MIC to "microphone")
        for ((src, label) in sources) {
            val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
            val ok = runCatching {
                r.setAudioSource(src)
                r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
                r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
                r.setAudioChannels(1)
                r.setAudioSamplingRate(44_100)
                r.setAudioEncodingBitRate(96_000)
                r.setOutputFile(f.absolutePath)
                r.prepare()
                r.start()
            }.isSuccess
            if (ok) {
                live = Live(f, System.currentTimeMillis(), "Phone $label", r)
                ticker.removeCallbacks(sample); ticker.postDelayed(sample, 1_000)
                return true
            }
            runCatching { r.reset(); r.release() }
            f.delete()
        }
        return false
    }

    /** Stops recording and hands back the finished file, or null if nothing was recording. */
    @Synchronized
    fun stop(): Live? {
        val l = live ?: return null
        ticker.removeCallbacks(sample)
        runCatching { l.peak = maxOf(l.peak, l.recorder.maxAmplitude) }
        live = null
        val ok = runCatching { l.recorder.stop() }.isSuccess
        runCatching { l.recorder.release() }
        if (!ok) { l.file.delete(); return null }
        return l
    }

    // ---- Notices -------------------------------------------------------------------------

    const val CHANNEL_QUIET = "keeping"
    const val NOTICE_ID = 41

    /** A silent, minimum-importance channel: no sound, no vibration, no pop-up, and on most phones no status-bar icon. */
    fun channel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val name = Str.t(R.string.during_calls)
        if (nm.getNotificationChannel(CHANNEL_QUIET)?.name?.toString() != name) {
            nm.createNotificationChannel(NotificationChannel(CHANNEL_QUIET, name, NotificationManager.IMPORTANCE_MIN).apply {
                description = Str.t(R.string.a_quiet_notice_while_a_call)
                setSound(null, null); enableVibration(false); setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_SECRET
            })
        }
    }

    /** After the language changes: gives a channel that is already there its new name. */
    fun renameChannel(context: Context) {
        if (context.getSystemService(NotificationManager::class.java)?.getNotificationChannel(CHANNEL_QUIET) != null) channel(context)
    }

    fun notice(context: Context, text: String, action: Pair<String, PendingIntent>? = null): Notification {
        channel(context)
        return Notification.Builder(context, CHANNEL_QUIET)
            .setSmallIcon(R.drawable.ic_notify)
            .setContentTitle(text)
            .setOngoing(true)
            .setShowWhen(false)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setCategory(Notification.CATEGORY_SERVICE)
            .apply { if (action != null) addAction(Notification.Action.Builder(null, action.first, action.second).build()) }
            .build()
    }
}

/**
 * Holds CallGuard in the foreground while a call is being kept, which Android requires for using the
 * microphone in the background. Its notice is silent and only visible in the pull-down shade.
 */
class RecordService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_KEEP -> {
                // From the "Keep this call" button in the manual-mode notice.
                CallCapture.askedToKeep = true
                goForeground()
                if (!CallCapture.recording) CallCapture.start(this)
                GuardService.instance?.speakerIfWanted()
            }
            ACTION_START -> goForeground()
            ACTION_STOP -> { stopForeground(STOP_FOREGROUND_REMOVE); stopSelf() }
        }
        return START_NOT_STICKY
    }

    /** Android can refuse a microphone service started in the background; recording then carries on through the call keeper alone. */
    private fun goForeground(): Boolean = runCatching {
        val n = CallCapture.notice(this, Str.t(R.string.keeping_a_copy_of_this_call))
        if (Build.VERSION.SDK_INT >= 30) startForeground(CallCapture.NOTICE_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE)
        else startForeground(CallCapture.NOTICE_ID, n)
        true
    }.getOrElse { stopSelf(); false }

    companion object {
        const val ACTION_START = "uk.jj.callguard.START"
        const val ACTION_STOP = "uk.jj.callguard.STOP"
        const val ACTION_KEEP = "uk.jj.callguard.KEEP"

        /** Tries to put CallGuard in the foreground for the microphone. Returns false if Android refused. */
        fun start(context: Context): Boolean = runCatching {
            context.startForegroundService(Intent(context, RecordService::class.java).setAction(ACTION_START)); true
        }.getOrDefault(false)

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, RecordService::class.java)) }
        }

        fun keepIntent(context: Context): PendingIntent = PendingIntent.getForegroundService(
            context, 7, Intent(context, RecordService::class.java).setAction(ACTION_KEEP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
    }
}
