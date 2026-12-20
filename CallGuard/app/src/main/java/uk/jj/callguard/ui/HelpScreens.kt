// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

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
        if (showBar) TopBar("Get help", onBack = { nav.back() })
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
            if (!showBar) Text("Get help", style = Type.display.copy(fontSize = Type.display.fontSize * 0.9f), color = p.ink, modifier = Modifier.statusBarsPadding().padding(top = 8.dp, bottom = 6.dp))
            Text("If a call worried you, you've done nothing wrong. Scammers are very convincing. Here's what to do.", style = Type.body, color = p.inkSoft)
            SectionLabel("Straight after the call")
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
            SectionLabel("Who to call")
            Help.all.forEach { line ->
                CalmCard(Modifier.fillMaxWidth().padding(bottom = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(line.name, style = Type.heading, color = p.ink)
                            Text(Format.number(line.number).let { if (line.number.length <= 4) line.number else it }, style = Type.bodyMedium, color = p.accent)
                        }
                        if (line.number != "7726") Box(Modifier.size(56.dp).clip(CircleShape).background(p.accent), contentAlignment = Alignment.Center) {
                            androidx.compose.material3.IconButton(onClick = { platform.dial(line.number) }) {
                                Icon(Icons.Outlined.Call, "Call ${line.name}", tint = if (p.dark) p.onInk else p.onInk, modifier = Modifier.size(28.dp))
                            }
                        }
                    }
                    Gap(8.dp)
                    Text(line.what, style = Type.small, color = p.inkSoft)
                    if (line.web.isNotBlank()) { Gap(6.dp); TextButtonCalm("Open website", color = p.accent) { platform.openUrl(line.web) } }
                }
            }
            Gap(8.dp)
            ListRow(Icons.Outlined.Lightbulb, "Signs of a scam call", "What scammers say and do", onClick = { nav.go(Route.Signs) })
            ListRow(Icons.Outlined.Balance, "Recording calls: your rights", "The general position in the UK", onClick = { nav.go(Route.Rights) })
            Gap(20.dp)
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}

@Composable
fun SignsScreen(nav: Nav) = BulletScreen("Signs of a scam", "Any one of these is a reason to hang up.", Help.signs, nav)

@Composable
fun RightsScreen(nav: Nav) = BulletScreen("Your rights", "Recording your own calls in the UK.", Help.rights, nav)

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
