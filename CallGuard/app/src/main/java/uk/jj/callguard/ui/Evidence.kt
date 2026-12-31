// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

import uk.jj.callguard.R
import uk.jj.callguard.Str
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.SaveAlt
import androidx.compose.material.icons.outlined.Send
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material.icons.outlined.Notes
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import uk.jj.callguard.data.CallRecord
import uk.jj.callguard.data.Settings
import uk.jj.callguard.data.Store
import uk.jj.callguard.data.Trusted
import uk.jj.callguard.data.Words
import uk.jj.callguard.logic.Flags
import uk.jj.callguard.logic.Format
import uk.jj.callguard.logic.Help
import uk.jj.callguard.speech.Transcriber

/**
 * Red card listing the scam tricks heard in the call, in plain words. Only shown when CallGuard is fairly sure: a strong
 * sign, or weaker signs of more than one kind. Ordinary words that scammers also use are only highlighted in the transcript.
 */
@Composable
fun WarningCard(c: CallRecord, s: Settings) {
    val p = LocalPalette.current
    val hits = remember(c.transcript, s.myWords) { Flags.find(c.transcript, s.myWords) }
    if (Flags.level(hits) != Flags.Level.SCAM) return
    val summary = Flags.summary(hits)
    SectionLabel(Str.t(R.string.warning_signs_heard))
    CalmCard(Modifier.fillMaxWidth().testTag("warnings"), border = p.danger.copy(alpha = 0.6f), color = p.danger.copy(alpha = 0.06f).compositeOnSurface(p.surface)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBubble(Icons.Outlined.WarningAmber, 46.dp, tint = p.danger, bg = p.danger.copy(alpha = 0.12f))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(Str.q(R.plurals.signs_of_a_scam_count, summary.size, summary.size), style = Type.heading, color = p.ink)
                Text(Str.t(R.string.things_scammers_say_were_heard_in), style = Type.small, color = p.inkSoft)
            }
        }
        summary.forEach { (g, phrases) ->
            Gap(14.dp)
            Text(g.title, style = Type.bodyMedium, color = p.danger)
            Text(Str.f(R.string.heard, phrases.joinToString(", ") { "\"$it\"" }), style = Type.small.copy(fontWeight = FontWeight.Medium), color = p.ink)
            Text(g.why, style = Type.small, color = p.inkSoft)
        }
    }
}

/** What was said, with warning words highlighted. Tap a line to hear that part. */
@Composable
fun TranscriptCard(c: CallRecord, s: Settings, platform: Platform, onSeek: (Long) -> Unit) {
    val p = LocalPalette.current
    val now by Transcriber.now.collectAsState()
    SectionLabel(Str.t(R.string.what_was_said))
    CalmCard(Modifier.fillMaxWidth().testTag("transcript")) {
        when {
            !s.writeDown && c.words != Words.DONE -> {
                Text(Str.t(R.string.writing_down_calls_is_switched_off), style = Type.body, color = p.inkSoft)
            }
            c.words == Words.WAITING || c.words == Words.WORKING -> {
                val going = now.first == c.id
                val frac by animateFloatAsState(if (going) now.second else 0f, label = "words")
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Notes, null, tint = p.accent, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(if (going) Str.t(R.string.writing_down_what_was_said) else Str.t(R.string.waiting_to_be_written_down), style = Type.bodyMedium, color = p.ink)
                }
                Gap(12.dp)
                if (going) LinearProgressIndicator(progress = { frac }, modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), color = p.accent, trackColor = p.inset, drawStopIndicator = {})
                else LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(8.dp).clip(CircleShape), color = p.accent, trackColor = p.inset)
                Gap(10.dp)
                Text(Str.t(R.string.this_happens_on_your_phone_and), style = Type.small, color = p.inkFaint)
            }
            c.words == Words.FAILED -> {
                Text(Str.t(R.string.callguard_couldnt_write_this_call_down), style = Type.body, color = p.inkSoft)
                Gap(10.dp)
                SecondaryButton(Str.t(R.string.try_again), Modifier.fillMaxWidth(), icon = Icons.Outlined.Refresh) { platform.writeDownAgain(c) }
            }
            c.transcript.isEmpty() -> Text(Str.t(R.string.no_speech_was_found_in_this), style = Type.body, color = p.inkSoft)
            else -> {
                val all = remember(c.transcript, s.myWords) { Flags.find(c.transcript, s.myWords) }
                val sure = Flags.level(all) == Flags.Level.SCAM
                val hits = remember(all) { all.groupBy { it.lineIndex } }
                // A likely scam is marked in red; otherwise the words are only marked lightly, as worth a look.
                val mark = if (sure) p.danger else p.warn
                Text(Str.t(R.string.written_down_on_your_phone_it), style = Type.small, color = p.inkFaint)
                if (!sure && all.isNotEmpty()) {
                    Gap(6.dp)
                    Text(Str.t(R.string.a_few_words_scammers_also_use), style = Type.small, color = p.inkSoft, modifier = Modifier.testTag("check-words"))
                }
                Gap(10.dp)
                c.transcript.forEachIndexed { i, line ->
                    val text = buildAnnotatedString {
                        var at = 0
                        hits[i].orEmpty().sortedBy { it.start }.filter { it.start >= 0 && it.end <= line.text.length }.forEach { h ->
                            if (h.start < at) return@forEach
                            if (h.start > at) append(line.text.substring(at, h.start))
                            withStyle(SpanStyle(background = mark.copy(alpha = if (sure) 0.18f else 0.14f), color = if (sure) p.danger else p.ink, fontWeight = if (sure) FontWeight.SemiBold else FontWeight.Medium)) { append(line.text.substring(h.start, h.end)) }
                            at = h.end
                        }
                        if (at < line.text.length) append(line.text.substring(at))
                    }
                    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable { onSeek(line.startMs) }.padding(vertical = 6.dp, horizontal = 4.dp)) {
                        Text(Format.clockTime(line.startMs), style = Type.counter.copy(fontSize = Type.small.fontSize), color = p.accent, modifier = Modifier.width(52.dp))
                        Text(text, style = Type.body, color = p.ink, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/** Evidence pack, trusted people, blocking and reporting. */
@Composable
fun ActSection(c: CallRecord, s: Settings, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    var making by remember { mutableStateOf(false) }
    var pack by remember { mutableStateOf<java.io.File?>(null) }
    var askHelp by remember { mutableStateOf(false) }
    SectionLabel(Str.t(R.string.get_help_with_this_call))
    CalmCard(Modifier.fillMaxWidth()) {
        Text(Str.t(R.string.evidence_pack), style = Type.heading, color = p.ink)
        Gap(4.dp)
        Text(Str.t(R.string.a_report_of_the_call_what), style = Type.small, color = p.inkSoft)
        Gap(14.dp)
        PrimaryButton(if (making) Str.t(R.string.making_it) else Str.t(R.string.make_evidence_pack), Modifier.fillMaxWidth().testTag("pack"), icon = Icons.Outlined.Inventory2, color = p.accent) {
            if (!making) { making = true; platform.makePack(c) { f -> making = false; if (f == null) platform.toast(Str.t(R.string.couldnt_make_the_pack)) else pack = f } }
        }
    }
    Gap(10.dp)
    CalmCard(Modifier.fillMaxWidth(), padding = androidx.compose.foundation.layout.PaddingValues(vertical = 6.dp)) {
        ListRow(Icons.Outlined.Sms, Str.t(R.string.ask_someone_i_trust_to_ring), if (s.trusted.isEmpty()) Str.t(R.string.add_people_you_trust_first) else s.trusted.joinToString { it.name }, onClick = {
            if (s.trusted.isEmpty()) nav.go(Route.Trusted) else askHelp = true
        })
        Divider()
        ListRow(Icons.Outlined.Call, Str.t(R.string.report_it_to_report_fraud), Str.t(R.string.t_0300_123_2040_or_online), onClick = { platform.dial(Help.reportFraud.number) })
        Divider()
        ListRow(Icons.Outlined.Language, Str.t(R.string.report_fraud_website), "reportfraud.police.uk", onClick = { platform.openUrl(Help.reportFraud.web) })
        if (c.number.isNotBlank()) {
            Divider()
            ListRow(Icons.Outlined.Block, Str.t(R.string.block_this_number), Str.t(R.string.copies_it_and_opens_your_blocked), onClick = { platform.blockNumber(c.number) })
        }
    }
    pack?.let { f ->
        AlertDialog(
            onDismissRequest = { pack = null }, containerColor = p.surface,
            title = { Text(Str.t(R.string.evidence_pack_ready), style = Type.heading, color = p.ink) },
            text = {
                Column {
                    Text(Str.t(R.string.who_would_you_like_to_send), style = Type.body, color = p.inkSoft)
                    Gap(12.dp)
                    s.trusted.forEach { t ->
                        ListRow(Icons.Outlined.Person, t.name, if (t.email.isNotBlank()) Str.t(R.string.by_email) else Str.t(R.string.choose_how_to_send), onClick = {
                            platform.sendFile(f, t, Str.t(R.string.call_evidence), Str.f(R.string.hi_this_is_the_recording_and, t.name.substringBefore(' '))); pack = null
                        })
                    }
                    ListRow(Icons.Outlined.Send, Str.t(R.string.send_another_way), Str.t(R.string.email_whatsapp_and_more), onClick = {
                        platform.sendFile(f, null, Str.t(R.string.call_evidence), Str.t(R.string.recording_and_report_of_a_call)); pack = null
                    })
                    ListRow(Icons.Outlined.SaveAlt, Str.t(R.string.save_to_my_phone), Str.t(R.string.choose_a_folder), onClick = {
                        platform.saveFile(f, "application/zip") { ok -> platform.toast(if (ok) Str.t(R.string.saved) else Str.t(R.string.not_saved_2)) }; pack = null
                    })
                }
            },
            confirmButton = { TextButtonCalm(Str.t(R.string.close), color = p.ink) { pack = null } },
        )
    }
    if (askHelp) AlertDialog(
        onDismissRequest = { askHelp = false }, containerColor = p.surface,
        title = { Text(Str.t(R.string.ask_for_a_call), style = Type.heading, color = p.ink) },
        text = {
            Column {
                Text(Str.t(R.string.opens_your_messages_with_a_text), style = Type.body, color = p.inkSoft)
                Gap(10.dp)
                s.trusted.filter { it.phone.isNotBlank() }.forEach { t ->
                    ListRow(Icons.Outlined.Person, t.name, Format.number(t.phone), onClick = {
                        val from = if (c.number.isBlank()) Str.t(R.string.a_hidden_number) else Format.number(c.number)
                        platform.text(t.phone, Str.f(R.string.hi_ive_just_had_a_call, t.name.substringBefore(' '), from))
                        askHelp = false
                    })
                }
                if (s.trusted.none { it.phone.isNotBlank() }) Text(Str.t(R.string.none_of_your_trusted_people_has), style = Type.small, color = p.inkFaint)
            }
        },
        confirmButton = { TextButtonCalm(Str.t(R.string.close), color = p.ink) { askHelp = false } },
    )
}

/** Up to three people the person trusts. */
@Composable
fun TrustedScreen(store: Store, platform: Platform, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    var editing by remember { mutableStateOf<Int?>(null) }   // index, or -1 for new
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var email by remember { mutableStateOf("") }
    var me by remember(s.reportName) { mutableStateOf(s.reportName) }
    fun open(i: Int) { editing = i; val t = s.trusted.getOrNull(i); name = t?.name.orEmpty(); phone = t?.phone.orEmpty(); email = t?.email.orEmpty() }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(Str.t(R.string.people_i_trust), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            Text(Str.t(R.string.up_to_three_people_such_as), style = Type.body, color = p.inkSoft)
            SectionLabel(Str.f(R.string.your_trusted_people_of_3, s.trusted.size))
            s.trusted.forEachIndexed { i, t ->
                CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp), onClick = { open(i) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconBubble(Icons.Outlined.Person, 46.dp, tint = p.accent, bg = p.accentSoft)
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text(t.name, style = Type.bodyMedium, color = p.ink)
                            Text(listOf(t.phone.takeIf { it.isNotBlank() }?.let { Format.number(it) }, t.email.ifBlank { null }).filterNotNull().joinToString(" · ").ifBlank { Str.t(R.string.no_number_or_email) }, style = Type.small, color = p.inkSoft)
                        }
                    }
                }
            }
            if (s.trusted.size < 3) {
                Gap(4.dp)
                SecondaryButton(Str.t(R.string.add_someone), Modifier.fillMaxWidth().testTag("addTrusted"), icon = Icons.Outlined.Add) { open(-1) }
            }
            SectionLabel(Str.t(R.string.your_name_on_reports))
            OutlinedTextField(
                value = me, onValueChange = { me = it; store.updateSettings { st -> st.copy(reportName = it.take(60)) } },
                modifier = Modifier.fillMaxWidth(), singleLine = true, textStyle = Type.body.copy(color = p.ink), shape = RoundedCornerShape(18.dp),
                placeholder = { Text(Str.t(R.string.optional_for_example_margaret_jones), style = Type.body, color = p.inkFaint) },
                colors = fieldColours(),
            )
            Gap(24.dp)
            Spacer(Modifier.navigationBarsPadding())
        }
    }
    editing?.let { i ->
        AlertDialog(
            onDismissRequest = { editing = null }, containerColor = p.surface,
            title = { Text(if (i < 0) Str.t(R.string.add_someone) else Str.t(R.string.edit), style = Type.heading, color = p.ink) },
            text = {
                Column {
                    SecondaryButton(Str.t(R.string.choose_from_my_contacts), Modifier.fillMaxWidth(), icon = Icons.Outlined.Contacts) {
                        platform.pickContact { n, ph -> if (n != null) name = n; if (ph != null) phone = ph }
                    }
                    Gap(12.dp)
                    Field(Str.t(R.string.name), name) { name = it }
                    Gap(8.dp)
                    Field(Str.t(R.string.mobile_number), phone, KeyboardType.Phone) { phone = it }
                    Gap(8.dp)
                    Field(Str.t(R.string.email_optional), email, KeyboardType.Email) { email = it }
                    if (i >= 0) { Gap(8.dp); TextButtonCalm(Str.t(R.string.remove), color = p.danger) { store.updateSettings { st -> st.copy(trusted = st.trusted.filterIndexed { k, _ -> k != i }) }; editing = null } }
                }
            },
            confirmButton = {
                TextButtonCalm(Str.t(R.string.save), color = p.accent) {
                    if (name.isNotBlank()) {
                        val t = Trusted(name.trim(), phone.trim(), email.trim())
                        store.updateSettings { st -> st.copy(trusted = if (i < 0) (st.trusted + t).take(3) else st.trusted.mapIndexed { k, o -> if (k == i) t else o }) }
                    }
                    editing = null
                }
            },
            dismissButton = { TextButtonCalm(Str.t(R.string.cancel), color = p.ink) { editing = null } },
        )
    }
}

@Composable
private fun fieldColours() = LocalPalette.current.let { p ->
    OutlinedTextFieldDefaults.colors(focusedBorderColor = p.accent, unfocusedBorderColor = p.line, focusedContainerColor = p.surface, unfocusedContainerColor = p.surface)
}

@Composable
private fun Field(label: String, value: String, type: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    OutlinedTextField(
        value = value, onValueChange = onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
        textStyle = Type.body.copy(color = p.ink), shape = RoundedCornerShape(16.dp), colors = fieldColours(),
        keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(keyboardType = type),
    )
}

/** The built-in warning phrases, and the person's own words. */
@Composable
fun WordsScreen(store: Store, nav: Nav) {
    val p = LocalPalette.current
    val s by store.settings.collectAsState()
    var word by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().imePadding()) {
        TopBar(Str.t(R.string.warning_words), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            Text(Str.t(R.string.when_a_call_is_written_down), style = Type.body, color = p.inkSoft)
            SectionLabel(Str.t(R.string.your_own_words))
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(word, { word = it }, Modifier.weight(1f).testTag("word"), singleLine = true, textStyle = Type.body.copy(color = p.ink), shape = RoundedCornerShape(18.dp),
                    placeholder = { Text(Str.t(R.string.add_a_word_or_phrase), style = Type.body, color = p.inkFaint) }, colors = fieldColours())
                Spacer(Modifier.width(10.dp))
                Box(Modifier.size(56.dp).clip(CircleShape).background(p.accent).clickable {
                    val w = word.trim().lowercase()
                    if (w.length >= 2 && w !in s.myWords) store.updateSettings { it.copy(myWords = it.myWords + w) }
                    word = ""
                }, contentAlignment = Alignment.Center) { Icon(Icons.Outlined.Add, Str.t(R.string.add), tint = if (p.dark) p.onInk else p.onInk) }
            }
            Gap(10.dp)
            if (s.myWords.isEmpty()) Text(Str.t(R.string.none_yet), style = Type.small, color = p.inkFaint)
            ChipFlow {
                s.myWords.forEach { w ->
                    Row(Modifier.clip(CircleShape).background(p.accentSoft).clickable { store.updateSettings { it.copy(myWords = it.myWords - w) } }.padding(start = 14.dp, end = 8.dp, top = 8.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(w, style = Type.smallMedium, color = p.accent)
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.Outlined.Close, Str.f(R.string.remove_2, w), tint = p.accent, modifier = Modifier.size(16.dp))
                    }
                }
            }
            SectionLabel(Str.t(R.string.built_in))
            Flags.groups.forEach { g ->
                CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    Text(g.title, style = Type.bodyMedium, color = p.ink)
                    Gap(2.dp)
                    Text(g.why, style = Type.small, color = p.inkSoft)
                    Gap(6.dp)
                    if (g.strong.isNotEmpty()) {
                        Gap(6.dp)
                        Text(Str.t(R.string.strong_signs), style = Type.smallMedium, color = p.danger)
                        Text(g.strong.joinToString(" · "), style = Type.small, color = p.inkSoft)
                    }
                    Gap(6.dp)
                    Text(if (g.strong.isEmpty()) Str.t(R.string.signs_when_heard_with_others) else Str.t(R.string.weaker_signs_only_flagged_with_others), style = Type.smallMedium, color = p.inkSoft)
                    Text(g.weak.joinToString(" · "), style = Type.small, color = p.inkFaint)
                }
            }
            Gap(24.dp)
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

/** Number of warning signs in a call, for the list pill. */
fun warningCount(c: CallRecord, s: Settings): Int = warningCount(c.transcript, s.myWords)

/** Number of kinds of scam talk heard, counted only when the call is a likely scam. */
fun warningCount(lines: List<uk.jj.callguard.data.Line>, mine: List<String>): Int {
    if (lines.isEmpty()) return 0
    val hits = Flags.find(lines, mine)
    return if (Flags.level(hits) == Flags.Level.SCAM) Flags.summary(hits).size else 0
}
