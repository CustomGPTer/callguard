// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.speech

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.MediaStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import uk.jj.callguard.CallGuardApp
import uk.jj.callguard.capture.Keeper
import uk.jj.callguard.data.Words
import java.io.File

/** Writes down kept calls one at a time, newest first, in the background. */
object Transcriber {

    /** The call being written down (or -1) and how far it has got (0..1). */
    private val _now = MutableStateFlow(-1L to 0f)
    val now: StateFlow<Pair<Long, Float>> = _now.asStateFlow()

    private fun app(c: Context) = c.applicationContext as CallGuardApp

    fun pending(c: Context) = app(c).store.calls.value.filter { it.words == Words.WAITING || it.words == Words.WORKING }

    /** Counts tries per call and position, so a recording that keeps stopping the engine is given up on, not retried for ever. */
    private fun tries(c: Context, id: Long, at: Long): Int {
        val p = c.getSharedPreferences("speech_tries", Context.MODE_PRIVATE)
        val key = "$id@$at"
        val n = p.getInt(key, 0) + 1
        p.edit().clear().putInt(key, n).apply()
        return n
    }

    /** Forgets past tries, for "Try again". */
    fun resetTries(c: Context) { c.getSharedPreferences("speech_tries", Context.MODE_PRIVATE).edit().clear().apply() }

    /** Works through waiting calls until [deadline], saving after every stretch. Returns true if nothing is left. Call off the main thread. */
    @Synchronized
    fun runPending(context: Context, deadline: Long = Long.MAX_VALUE): Boolean {
        val store = app(context).store
        if (!store.settings.value.writeDown) return true
        while (true) {
            if (System.currentTimeMillis() > deadline) return false
            val next = pending(context).maxByOrNull { it.addedAt } ?: return true
            if (tries(context, next.id, next.wordsAt) > 3) {
                store.updateCall(next.id) { it.copy(words = Words.FAILED) }; continue
            }
            store.updateCall(next.id) { it.copy(words = Words.WORKING) }
            _now.value = next.id to (if (next.durationMs > 0) (next.wordsAt / next.durationMs.toFloat()).coerceIn(0f, 1f) else 0f)
            val tmp = File(context.cacheDir, "speech").apply { mkdirs(); listFiles()?.forEach { it.delete() } }.let { File(it, "w${next.id}") }
            val part = try {
                tmp.outputStream().use { app(context).vault.open(next.file, it) }
                Speech.transcribe(context.assets, tmp, next.wordsAt, deadline, progress = { p -> _now.value = next.id to p }) { lines, at ->
                    store.updateCall(next.id) { it.copy(transcript = Tidy.merge(it.transcript + lines), wordsAt = at) }
                }
            } catch (_: Throwable) { null } finally { tmp.delete() }
            when {
                part == null -> store.updateCall(next.id) { it.copy(words = Words.FAILED) }
                part.finished -> store.updateCall(next.id) { it.copy(words = Words.DONE, wordsAt = part.atMs) }
                else -> { _now.value = -1L to 0f; return false }   // out of time: carries on in the next job from where it stopped
            }
            _now.value = -1L to 0f
        }
    }
}

/**
 * Background work, run by Android's job scheduler so it carries on with the app closed:
 * - "watch": wakes whenever a new audio file appears on the phone (the phone's own call recorder saving a call),
 *   brings it in and writes it down. Works without the call keeper.
 * - "now": writes down anything waiting, straight away.
 */
class CallJobs : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        val ctx = applicationContext
        running = true
        Thread {
            val deadline = System.currentTimeMillis() + 8 * 60_000L
            File(ctx.cacheDir, "shared").listFiles()?.filter { System.currentTimeMillis() - it.lastModified() > 60 * 60_000L }?.forEach { it.delete() }
            var done = true
            runCatching {
                if (params.jobId == WATCH) {
                    // The phone's recorder may still be finishing its file: look now and again shortly after.
                    Thread.sleep(8_000); Keeper.importPhone(ctx)
                    Thread.sleep(15_000); Keeper.importPhone(ctx)
                }
                done = Transcriber.runPending(ctx, deadline)
            }
            running = false
            if (params.jobId == WATCH) watch(ctx, force = true)
            // Out of time, or a call came in while finishing: carry on in a fresh job.
            if (!done || Transcriber.pending(ctx).any { it.words == uk.jj.callguard.data.Words.WAITING }) now(ctx)
            jobFinished(params, false)
        }.start()
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean = true

    companion object {
        /** A job is already working through the list; it picks up anything new before it stops. */
        @Volatile var running = false
        const val WATCH = 101
        const val NOW = 102

        private fun js(c: Context) = c.getSystemService(JobScheduler::class.java)

        /** Listens for new audio files (the phone's call recorder). Re-set after every run. */
        fun watch(c: Context, force: Boolean = false) {
            val s = (c.applicationContext as CallGuardApp).store.settings.value
            if (!s.onboarded || (!s.usePhoneRecorder && s.folderUri.isBlank())) { js(c)?.cancel(WATCH); return }
            // Scheduling again would cancel a watcher that is set (or busy bringing a recording in).
            if (!force && runCatching { js(c)?.getPendingJob(WATCH) }.getOrNull() != null) return
            runCatching {
                js(c)?.schedule(
                    JobInfo.Builder(WATCH, ComponentName(c, CallJobs::class.java))
                        .addTriggerContentUri(JobInfo.TriggerContentUri(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, JobInfo.TriggerContentUri.FLAG_NOTIFY_FOR_DESCENDANTS))
                        .setTriggerContentUpdateDelay(3_000).setTriggerContentMaxDelay(20_000)
                        .build()
                )
            }
        }

        /** Writes down anything waiting, as soon as Android allows. */
        fun now(c: Context) {
            if (running) return
            runCatching {
                if (js(c)?.getPendingJob(NOW) != null) return
                js(c)?.schedule(JobInfo.Builder(NOW, ComponentName(c, CallJobs::class.java)).setOverrideDeadline(2_000).build())
            }
        }
    }
}

/** Sets the watcher again after the phone restarts or the app is updated. */
class StartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        CallJobs.watch(context)
        if (Transcriber.pending(context).isNotEmpty()) CallJobs.now(context)
    }
}
