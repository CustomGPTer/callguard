// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.data

import uk.jj.callguard.R
import uk.jj.callguard.Str
import org.json.JSONArray
import org.json.JSONObject

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Which calls CallGuard keeps a copy of. */
enum class RecordRule(private val titleId: Int, private val helpId: Int) {
    UNKNOWN(R.string.rule_unknown, R.string.rule_unknown_help),
    ALL(R.string.rule_all, R.string.rule_all_help),
    MANUAL(R.string.rule_manual, R.string.rule_manual_help);

    val title: String get() = Str.t(titleId)
    val help: String get() = Str.t(helpId)
}

/** Where a recording came from. */
enum class Source(private val labelId: Int) {
    PHONE(R.string.phones_own_call_recorder),
    BUILTIN(R.string.callguard_recorder),
    FOLDER(R.string.recordings_folder);

    val label: String get() = Str.t(labelId)
}

enum class Direction(private val labelId: Int) {
    IN(R.string.incoming_call), OUT(R.string.outgoing_call), UNKNOWN(R.string.direction_call);

    val label: String get() = Str.t(labelId)
}

/** How big the writing is everywhere in the app. */
enum class TextSize(private val titleId: Int, val scale: Float) {
    LARGE(R.string.size_large, 1.0f), LARGER(R.string.size_larger, 1.15f), LARGEST(R.string.size_largest, 1.3f);

    val title: String get() = Str.t(titleId)
}

data class Settings(
    val onboarded: Boolean = false,
    val setupAt: Long = 0,
    val simpleMode: Boolean = true,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val textSize: TextSize = TextSize.LARGER,
    val reduceMotion: Boolean = false,
    val rule: RecordRule = RecordRule.UNKNOWN,
    /** Bring in recordings made by the phone's own call recorder (Samsung and others). */
    val usePhoneRecorder: Boolean = false,
    /** The person has said the phone's own automatic call recording is switched on. */
    val phoneRecorderConfirmed: Boolean = false,
    /** Use CallGuard's own recorder (accessibility service + microphone). */
    val useBuiltIn: Boolean = true,
    /** Press the speaker button at the start of a call so the caller is caught clearly. */
    val autoSpeaker: Boolean = true,
    val folderUri: String = "",
    val folderName: String = "",
    /** Phone recordings older than this are not brought in automatically. */
    val importFrom: Long = 0,
    val pinHash: String = "",
    val pinSalt: String = "",
    val pinLength: Int = 4,
    val lockBiometric: Boolean = true,
    val launcherIcon: String = "shield",
    val launcherName: String = "callguard",
    /** Write down what was said in each kept call, on the phone. */
    val writeDown: Boolean = true,
    /** The person's own extra warning words, on top of the built-in list. */
    val myWords: List<String> = emptyList(),
    /** Up to three people the person trusts, for sending evidence or asking for a call. */
    val trusted: List<Trusted> = emptyList(),
    /** Name printed on evidence reports. Optional. */
    val reportName: String = "",
    /** Backup key, made from the backup password (the password itself is never kept), and its salt. */
    val backupKey: String = "",
    val backupSalt: String = "",
    val backupAuto: Boolean = false,
    val backupFolderUri: String = "",
    val backupFolderName: String = "",
    val backupLastAt: Long = 0,
    val backupLastError: String = "",
    /** Set when CallGuard's own recorder couldn't record a call properly; cleared by the next good recording. */
    val captureProblem: String = "",
    /** The guide has been opened, or put off, so the home screen stops offering it. */
    val guideSeen: Boolean = false,
    /** Settings layout version, for one-off changes when the app is updated. */
    val schema: Int = 2,
) {
    val hasBackupPassword: Boolean get() = backupKey.isNotEmpty()
    /** The name shown at the top of the app: the one on the home screen. */
    val appTitle: String get() = uk.jj.callguard.LauncherSwitcher.label(launcherName)
    /** The same name for backup files, always in English so older backups are still recognised. */
    val fileTitle: String get() = when (launcherName) { "notes" -> "Notes"; "tools" -> "Tools"; else -> "CallGuard" }
    val hasPin: Boolean get() = pinHash.isNotEmpty()

    fun toJson() = JSONObject().apply {
        put("onboarded", onboarded); put("setupAt", setupAt); put("simpleMode", simpleMode); put("theme", theme.name)
        put("textSize", textSize.name); put("reduceMotion", reduceMotion); put("rule", rule.name)
        put("usePhoneRecorder", usePhoneRecorder); put("phoneRecorderConfirmed", phoneRecorderConfirmed); put("useBuiltIn", useBuiltIn)
        put("autoSpeaker", autoSpeaker); put("folderUri", folderUri); put("folderName", folderName); put("importFrom", importFrom)
        put("pinHash", pinHash); put("pinSalt", pinSalt); put("pinLength", pinLength); put("lockBiometric", lockBiometric)
        put("launcherIcon", launcherIcon); put("launcherName", launcherName)
        put("writeDown", writeDown); put("myWords", JSONArray(myWords)); put("reportName", reportName)
        put("trusted", JSONArray().apply { trusted.forEach { put(it.toJson()) } })
        put("backupKey", backupKey); put("backupSalt", backupSalt); put("backupAuto", backupAuto); put("backupFolderUri", backupFolderUri)
        put("backupFolderName", backupFolderName); put("backupLastAt", backupLastAt); put("backupLastError", backupLastError)
        put("captureProblem", captureProblem); put("guideSeen", guideSeen); put("schema", schema)
    }

    companion object {
        fun fromJson(o: JSONObject): Settings {
            val d = Settings()
            return migrate(o.optInt("schema", 1), Settings(
                onboarded = o.optBoolean("onboarded", d.onboarded), setupAt = o.optLong("setupAt", d.setupAt),
                simpleMode = o.optBoolean("simpleMode", d.simpleMode),
                theme = enumOr(o.optString("theme"), d.theme), textSize = enumOr(o.optString("textSize"), d.textSize),
                reduceMotion = o.optBoolean("reduceMotion", d.reduceMotion), rule = enumOr(o.optString("rule"), d.rule),
                usePhoneRecorder = o.optBoolean("usePhoneRecorder", d.usePhoneRecorder),
                phoneRecorderConfirmed = o.optBoolean("phoneRecorderConfirmed", d.phoneRecorderConfirmed),
                useBuiltIn = o.optBoolean("useBuiltIn", d.useBuiltIn), autoSpeaker = o.optBoolean("autoSpeaker", d.autoSpeaker),
                folderUri = o.optString("folderUri", d.folderUri), folderName = o.optString("folderName", d.folderName),
                importFrom = o.optLong("importFrom", d.importFrom),
                pinHash = o.optString("pinHash", d.pinHash), pinSalt = o.optString("pinSalt", d.pinSalt),
                pinLength = o.optInt("pinLength", d.pinLength), lockBiometric = o.optBoolean("lockBiometric", d.lockBiometric),
                launcherIcon = o.optString("launcherIcon", d.launcherIcon), launcherName = o.optString("launcherName", d.launcherName),
                writeDown = o.optBoolean("writeDown", d.writeDown), myWords = o.optJSONArray("myWords").strings().filter { it.isNotBlank() },
                trusted = o.optJSONArray("trusted").objects().map { Trusted.fromJson(it) }.take(3), reportName = o.optString("reportName"),
                backupKey = o.optString("backupKey"), backupSalt = o.optString("backupSalt"), backupAuto = o.optBoolean("backupAuto"),
                backupFolderUri = o.optString("backupFolderUri"), backupFolderName = o.optString("backupFolderName"),
                backupLastAt = o.optLong("backupLastAt"), backupLastError = o.optString("backupLastError"),
                captureProblem = o.optString("captureProblem"), guideSeen = o.optBoolean("guideSeen"),
            ))
        }

        /**
         * Version 1 used the phone's own recorder on Samsung phones. Newer Samsung software tells the caller it is
         * recording, so phones set up that way move to CallGuard's own silent recorder.
         */
        fun migrate(from: Int, s: Settings): Settings {
            if (from >= 2) return s
            val moved = if (s.onboarded && s.usePhoneRecorder && !s.useBuiltIn) s.copy(useBuiltIn = true, usePhoneRecorder = false) else s
            return moved.copy(schema = 2)
        }
    }
}

/** One kept call. The audio itself sits encrypted in the vault under [file]. */
data class CallRecord(
    val id: Long,
    /** When the call started. */
    val time: Long,
    val durationMs: Long,
    val number: String,
    /** Contact name if the number is saved, otherwise empty. */
    val name: String = "",
    val known: Boolean = false,
    val direction: Direction = Direction.UNKNOWN,
    val source: Source,
    val file: String,
    /** SHA-256 of the audio exactly as it was captured, before encryption. */
    val sha256: String,
    val size: Long,
    val original: String = "",
    val mime: String = "audio/mp4",
    val evidence: Boolean = false,
    val scam: Boolean = false,
    val note: String = "",
    val heard: Boolean = false,
    val addedAt: Long = time,
    /** How it was captured, e.g. "Microphone with speaker on". */
    val capture: String = "",
    val words: Words = Words.WAITING,
    /** How far through the recording writing down has got, in milliseconds. */
    val wordsAt: Long = 0,
    /** What was said, written down on the phone. */
    val transcript: List<Line> = emptyList(),
) {
    val who: String get() = name.ifBlank { number.ifBlank { "Hidden number" } }

    fun toJson() = JSONObject().apply {
        put("id", id); put("time", time); put("durationMs", durationMs); put("number", number); put("name", name); put("known", known)
        put("direction", direction.name); put("source", source.name); put("file", file); put("sha256", sha256); put("size", size)
        put("original", original); put("mime", mime); put("evidence", evidence); put("scam", scam); put("note", note); put("heard", heard)
        put("addedAt", addedAt); put("capture", capture); put("words", words.name); put("wordsAt", wordsAt)
        put("transcript", JSONArray().apply { transcript.forEach { put(JSONObject().put("s", it.startMs).put("e", it.endMs).put("t", it.text)) } })
    }

    companion object {
        fun fromJson(o: JSONObject) = CallRecord(
            id = o.getLong("id"), time = o.getLong("time"), durationMs = o.optLong("durationMs"), number = o.optString("number"),
            name = o.optString("name"), known = o.optBoolean("known"), direction = enumOr(o.optString("direction"), Direction.UNKNOWN),
            source = enumOr(o.optString("source"), Source.BUILTIN), file = o.getString("file"), sha256 = o.optString("sha256"),
            size = o.optLong("size"), original = o.optString("original"), mime = o.optString("mime", "audio/mp4"),
            evidence = o.optBoolean("evidence"), scam = o.optBoolean("scam"), note = o.optString("note"), heard = o.optBoolean("heard"),
            addedAt = o.optLong("addedAt", o.getLong("time")), capture = o.optString("capture"),
            words = enumOr(o.optString("words"), Words.WAITING), wordsAt = o.optLong("wordsAt"),
            transcript = o.optJSONArray("transcript").objects().map { Line(it.optLong("s"), it.optLong("e"), it.optString("t")) },
        )
    }
}

/** Where writing down a call has got to. */
enum class Words { WAITING, WORKING, DONE, FAILED, OFF }

/** One stretch of speech: when it starts and ends in the recording, and what was said. */
data class Line(val startMs: Long, val endMs: Long, val text: String)

/** Someone the person trusts. */
data class Trusted(val name: String, val phone: String = "", val email: String = "") {
    fun toJson() = JSONObject().put("name", name).put("phone", phone).put("email", email)
    companion object { fun fromJson(o: JSONObject) = Trusted(o.optString("name"), o.optString("phone"), o.optString("email")) }
}

inline fun <reified T : Enum<T>> enumOr(name: String?, fallback: T): T =
    runCatching { enumValueOf<T>(name ?: "") }.getOrDefault(fallback)

fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
fun JSONArray?.strings(): List<String> = if (this == null) emptyList() else (0 until length()).map { optString(it) }
