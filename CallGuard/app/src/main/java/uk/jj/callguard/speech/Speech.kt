// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.speech

import android.content.res.AssetManager
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import uk.jj.callguard.data.Line
import java.io.File
import java.nio.ByteOrder

/** The on-device speech engine. The English model ships inside the app; nothing is downloaded or sent. */
object Speech {
    private var loaded = false

    @Synchronized
    fun load(): Boolean {
        if (!loaded) loaded = runCatching { System.loadLibrary("speech") }.isSuccess
        return loaded
    }

    const val MODEL = "speech/en.bin"
    const val RATE = 16_000
    /** Audio is written down in stretches of this length, so long calls don't need much memory. */
    private const val SLICE_S = 120
    /** Calls longer than this are only written down for the first part. */
    const val MAX_MS = 60 * 60_000L

    @JvmStatic external fun open(assets: AssetManager, path: String): Long
    @JvmStatic external fun close(ctx: Long)
    @JvmStatic external fun run(ctx: Long, threads: Int, audio: FloatArray): Int
    @JvmStatic external fun count(ctx: Long): Int
    @JvmStatic external fun textBytes(ctx: Long, i: Int): ByteArray
    /** Bad or cut-off characters become the replacement mark rather than stopping the app. */
    fun text(ctx: Long, i: Int): String = String(textBytes(ctx, i), Charsets.UTF_8)
    @JvmStatic external fun start(ctx: Long, i: Int): Long
    @JvmStatic external fun end(ctx: Long, i: Int): Long

    fun threads() = Runtime.getRuntime().availableProcessors().coerceIn(2, 6) - 1

    /** What one sitting of writing down produced. */
    data class Part(val lines: List<Line>, val atMs: Long, val finished: Boolean)

    /**
     * Writes down [audioFile] from [fromMs], one two-minute stretch at a time. After each stretch [onStretch] gets the
     * new lines and how far it has got, so the work is saved as it goes and a stopped job picks up where it left off.
     * Stops early (finished = false) once [deadline] passes. Returns null if the engine or the audio couldn't be opened.
     */
    fun transcribe(assets: AssetManager, audioFile: File, fromMs: Long = 0, deadline: Long = Long.MAX_VALUE,
                   progress: (Float) -> Unit = {}, onStretch: (List<Line>, Long) -> Unit = { _, _ -> }): Part? {
        if (!load()) return null
        val (pcm, size) = Decode.toMono16k(audioFile, MAX_MS) ?: return null
        if (size < RATE) return Part(emptyList(), size * 1000L / RATE, true)
        val ctx = open(assets, MODEL)
        if (ctx == 0L) return null
        try {
            val out = ArrayList<Line>()
            val slice = SLICE_S * RATE
            var at = ((fromMs * RATE) / 1000).toInt().coerceIn(0, size)
            while (at < size) {
                if (System.currentTimeMillis() > deadline) return Part(out, at * 1000L / RATE, false)
                val (from, n) = Stretch.next(at, size, slice, RATE)
                val f = FloatArray(n) { pcm[from + it] / 32768f }
                if (run(ctx, threads(), f) != 0) return null
                val base = from * 1000L / RATE
                val atMs = at * 1000L / RATE
                val fresh = ArrayList<Line>()
                for (i in 0 until count(ctx)) {
                    val t = Tidy.text(text(ctx, i))
                    val s0 = base + start(ctx, i) * 10
                    if (t.isNotBlank() && Stretch.isNew(s0, atMs)) fresh += Line(s0, base + end(ctx, i) * 10, t)
                }
                at = from + n
                out += fresh
                onStretch(fresh, at * 1000L / RATE)
                progress(at / size.toFloat())
            }
            return Part(out, size * 1000L / RATE, true)
        } finally {
            close(ctx)
        }
    }
}

/**
 * How the recording is cut into stretches. Each stretch after the first starts [overlap] samples early, so a word
 * cut at the join is heard whole; speech that starts in that overlap was already written down and is dropped.
 */
object Stretch {
    /** Start and length of the stretch that carries on from sample [at]. */
    fun next(at: Int, size: Int, slice: Int, overlap: Int): Pair<Int, Int> {
        val from = (at - overlap).coerceAtLeast(0)
        return from to minOf(slice + (at - from), size - from)
    }

    /** Whether a piece of speech starting at [startMs] is new, given writing down had reached [atMs]. */
    fun isNew(startMs: Long, atMs: Long) = atMs == 0L || startMs >= atMs - 300
}

/** Cleans up what the engine writes. */
object Tidy {
    private val noise = Regex("^[\\[(].*[\\])]$")  // [MUSIC], (phone ringing) and the like

    fun text(raw: String): String {
        val t = raw.replace("\uFFFD", "").trim().replace(Regex("\\s+"), " ")
        if (noise.matches(t)) return ""
        if (t.all { !it.isLetterOrDigit() }) return ""
        return t
    }

    /** Joins very short pieces onto the one before so the transcript reads in sentences. */
    fun merge(lines: List<Line>): List<Line> {
        val out = ArrayList<Line>()
        for (l in lines) {
            val prev = out.lastOrNull()
            if (prev != null && (prev.text.length < 25 || l.text.length < 12) && l.startMs - prev.endMs < 1500 && (prev.text + l.text).length < 220 && !prev.text.endsWith("?")) {
                out[out.lastIndex] = Line(prev.startMs, l.endMs, prev.text + " " + l.text)
            } else out += l
        }
        return out
    }
}

/** Decodes any audio the phone can play (AAC, AMR, MP3…) into 16 kHz mono 16-bit samples. */
object Decode {
    /** Returns the samples and how many of them are filled. */
    fun toMono16k(file: File, maxMs: Long): Pair<ShortArray, Int>? = runCatching {
        val ex = MediaExtractor()
        ex.setDataSource(file.absolutePath)
        val track = (0 until ex.trackCount).firstOrNull { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
        ex.selectTrack(track)
        val fmt = ex.getTrackFormat(track)
        val mime = fmt.getString(MediaFormat.KEY_MIME)!!
        var rate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        val codec = MediaCodec.createDecoderByType(mime)
        codec.configure(fmt, null, null, 0)
        codec.start()
        val durUs = if (fmt.containsKey(MediaFormat.KEY_DURATION)) fmt.getLong(MediaFormat.KEY_DURATION) else 0L
        val out = Resampler(maxMs, (durUs / 1_000_000 + 2).toInt() * Speech.RATE)
        val info = MediaCodec.BufferInfo()
        var inputDone = false
        var outputDone = false
        try {
            while (!outputDone && !out.full) {
                if (!inputDone) {
                    val ii = codec.dequeueInputBuffer(10_000)
                    if (ii >= 0) {
                        val buf = codec.getInputBuffer(ii)!!
                        val n = ex.readSampleData(buf, 0)
                        if (n < 0) { codec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); inputDone = true }
                        else { codec.queueInputBuffer(ii, 0, n, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val oi = codec.dequeueOutputBuffer(info, 10_000)
                when {
                    oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED -> {
                        val f = codec.outputFormat
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    oi >= 0 -> {
                        val buf = codec.getOutputBuffer(oi)!!
                        buf.position(info.offset); buf.limit(info.offset + info.size)
                        val sb = buf.order(ByteOrder.nativeOrder()).asShortBuffer()
                        val s = ShortArray(sb.remaining()); sb.get(s)
                        out.add(s, channels, rate)
                        codec.releaseOutputBuffer(oi, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) outputDone = true
                    }
                }
            }
        } finally {
            runCatching { codec.stop() }; runCatching { codec.release() }; runCatching { ex.release() }
        }
        out.raw()
    }.getOrNull()
}

/** Mixes to mono and resamples to 16 kHz (linear), collecting into a growing buffer. */
class Resampler(maxMs: Long, expected: Int = 0) {
    private val limit = (maxMs / 1000 * Speech.RATE).toInt()
    // Sized from the file's length up front, so a long call isn't copied while it's decoded.
    private var data = ShortArray(if (expected > 0) minOf(expected, limit) else Speech.RATE * 60)
    private var size = 0
    private var pos = 0.0  // position in the source stream, in source samples
    private var srcIndex = 0L
    private var last = 0f
    val full get() = size >= limit

    fun add(interleaved: ShortArray, channels: Int, rate: Int) {
        val ch = channels.coerceAtLeast(1)
        val frames = interleaved.size / ch
        val step = rate.toDouble() / Speech.RATE
        for (f in 0 until frames) {
            var sum = 0
            for (c in 0 until ch) sum += interleaved[f * ch + c]
            val v = sum.toFloat() / ch
            // Emit every output sample that falls between the previous source sample and this one.
            while (pos <= srcIndex && size < limit) {
                val frac = (pos - (srcIndex - 1)).toFloat().coerceIn(0f, 1f)
                push((last + (v - last) * frac).toInt().coerceIn(-32768, 32767).toShort())
                pos += step
            }
            last = v
            srcIndex++
        }
    }

    private fun push(s: Short) {
        if (size == data.size) data = data.copyOf(minOf(limit, maxOf(data.size * 3 / 2, data.size + Speech.RATE)))
        data[size++] = s
    }

    fun result(): ShortArray = data.copyOf(size)

    /** The samples without copying them (only the first [Pair.second] are filled). */
    fun raw(): Pair<ShortArray, Int> = data to size
}
