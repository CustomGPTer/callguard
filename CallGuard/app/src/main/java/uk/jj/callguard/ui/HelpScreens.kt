// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

import uk.jj.callguard.R
import uk.jj.callguard.Str
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import uk.jj.callguard.logic.Format
import uk.jj.callguard.logic.Help

/** What to do after a scam call, and who to ring. */
@Composable
fun HelpScreen(platform: Platform, nav: Nav, showBar: Boolean) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize()) {
        if (showBar) TopBar(Str.t(R.string.get_help), onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            if (!showBar) Text(Str.t(R.string.get_help), style = Type.display.copy(fontSize = Type.display.fontSize * 0.9f), color = p.ink, modifier = Modifier.statusBarsPadding().padding(top = 8.dp, bottom = 6.dp))
            Text(Str.t(R.string.if_a_call_worried_you_youve), style = Type.body, color = p.inkSoft)
            SectionLabel(Str.t(R.string.straight_after_the_call))
            CalmCard(Modifier.fillMaxWidth()) {
                Help.afterCall.forEachIndexed { i, step ->
                    Row(Modifier.padding(bottom = if (i == Help.afterCall.lastIndex) 0.dp else 14.dp)) {
                        Box(Modifier.size(32.dp).clip(CircleShape).background(p.accentSoft), contentAlignment = Alignment.Center) {
                            Text("${i + 1}", style = Type.bodyMedium, color = p.accent)
                        }
                        Spacer(Modifier.width(12.dp))
                        Text(step, style = Type.body, color = p.ink, modifier = Modifier.weight(1f))
                    }
                }
            }
            SectionLabel(Str.t(R.string.who_to_call))
            Help.all.forEach { line ->
                CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(line.name, style = Type.heading, color = p.ink)
                            Text(Format.number(line.number).let { if (line.number.length <= 4) line.number else it }, style = Type.bodyMedium, color = p.accent)
                        }
                        if (line.number != "7726") Box(Modifier.size(56.dp).clip(CircleShape).background(p.accent), contentAlignment = Alignment.Center) {
                            androidx.compose.material3.IconButton(onClick = { platform.dial(line.number) }) {
                                Icon(Icons.Outlined.Call, Str.f(R.string.call, line.name), tint = if (p.dark) p.onInk else p.onInk, modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                    Gap(8.dp)
                    Text(line.what, style = Type.small, color = p.inkSoft)
                    if (line.web.isNotBlank()) { Gap(6.dp); TextButtonCalm(Str.t(R.string.open_website), color = p.accent) { platform.openUrl(line.web) } }
                }
            }
            Gap(8.dp)
            ListRow(Icons.Outlined.MenuBook, Str.t(R.string.guide_title), Str.t(R.string.guide_card_text), onClick = { nav.go(Route.Guide) })
            ListRow(Icons.Outlined.Lightbulb, Str.t(R.string.signs_of_a_scam_call), Str.t(R.string.what_scammers_say_and_do), onClick = { nav.go(Route.Signs) })
            ListRow(Icons.Outlined.Balance, Str.t(R.string.recording_calls_your_rights), Str.t(R.string.the_general_position_in_the_uk), onClick = { nav.go(Route.Rights) })
            Gap(20.dp)
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
fun SignsScreen(nav: Nav) = BulletScreen(Str.t(R.string.signs_of_a_scam), Str.t(R.string.any_one_of_these_is_a), Help.signs, nav)

@Composable
fun RightsScreen(nav: Nav) = BulletScreen(Str.t(R.string.your_rights), Str.t(R.string.recording_your_own_calls_in_the), Help.rights, nav)

@Composable
private fun BulletScreen(title: String, intro: String, lines: List<String>, nav: Nav) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize()) {
        TopBar(title, onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            Text(intro, style = Type.body, color = p.inkSoft, textAlign = TextAlign.Start)
            Gap(16.dp)
            CalmCard(Modifier.fillMaxWidth()) {
                lines.forEachIndexed { i, l ->
                    Row(Modifier.padding(bottom = if (i == lines.lastIndex) 0.dp else 14.dp)) {
                        Box(Modifier.padding(top = 9.dp).size(8.dp).clip(CircleShape).background(p.accent))
                        Spacer(Modifier.width(14.dp))
                        Text(l, style = Type.body, color = p.ink, modifier = Modifier.weight(1f))
                    }
                }
            }
            Gap(24.dp)
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}
