// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.ui

import uk.jj.callguard.R
import uk.jj.callguard.Str
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SupportAgent
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SupportAgent
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import uk.jj.callguard.capture.Health
import uk.jj.callguard.data.CallRecord
import uk.jj.callguard.data.Store

/** Things that need the phone itself; swapped out in tests. */
interface Platform {
    /** What the phone currently allows: permissions granted and whether the call keeper is on. */
    fun health(): Health
    fun requestPermissions(perms: List<String>, onDone: () -> Unit) { onDone() }
    fun openAccessibility() {}
    fun openAppInfo() {}
    fun openPhoneApp() {}
    /** Looks for new phone call recordings; [everything] brings in all of them regardless of date or rule. */
    fun importNow(everything: Boolean, onDone: (Int) -> Unit) { onDone(0) }
    fun countEarlier(onDone: (Int) -> Unit) { onDone(0) }
    /** Re-checks a recording's fingerprint. Null if it couldn't be read at all. */
    fun verify(rec: CallRecord, onDone: (Boolean?) -> Unit) { onDone(null) }
    fun deleteCall(rec: CallRecord) {}
    /** Unlocks a recording to a temporary file for playing. */
    fun audioFor(rec: CallRecord, onReady: (String?) -> Unit) { onReady(null) }
    fun releaseAudio() {}
    fun pickFolder(onDone: (uri: String?, name: String?) -> Unit) { onDone(null, null) }
    /** Builds the evidence pack zip for a call, off the main thread. */
    fun makePack(rec: CallRecord, onReady: (java.io.File?) -> Unit) { onReady(null) }
    /** Sends a file: by email to [to] if they have an email address, otherwise through the phone's share menu. */
    fun sendFile(file: java.io.File, to: uk.jj.callguard.data.Trusted?, subject: String, body: String) {}
    fun saveFile(file: java.io.File, mime: String, onDone: (Boolean) -> Unit) { onDone(false) }
    /** Opens the messages app with a text ready to send. */
    fun text(phone: String, message: String) {}
    /** Copies the number and opens the phone's blocked numbers list. */
    fun blockNumber(number: String) {}
    fun pickContact(onDone: (name: String?, phone: String?) -> Unit) { onDone(null, null) }
    /** Puts a call back in the queue to be written down. */
    fun writeDownAgain(rec: CallRecord?) {}
    /** Asks where to save a backup (phone, SD card or Google Drive), then writes it. Null result means it worked. */
    fun backupNow(fileName: String, onDone: (String?) -> Unit) { onDone("Not available") }
    /** Lets the person choose a backup file; gives back its address. */
    fun pickBackup(onPicked: (String?) -> Unit) { onPicked(null) }
    fun restore(uri: String, password: String, onDone: (Boolean, String) -> Unit) { onDone(false, "Not available") }
    fun backupToFolderNow(onDone: (String?) -> Unit) { onDone("Not available") }
    /** Setup has just finished: start watching for the phone's call recordings. */
    fun started() {}
    fun dial(number: String)
    fun openUrl(url: String)
    fun email(to: String, subject: String) {}
    fun applyLauncher(icon: String, name: String)
    /** Shows the app in another language ("" follows the phone), staying on the same screen. */
    fun language(tag: String) {}
    fun canUseBiometric(): Boolean
    fun askBiometric(onSuccess: () -> Unit)
    fun keepScreenOn(on: Boolean) {}
    fun toast(text: String)
    fun now(): Long = System.currentTimeMillis()
    val versionName: String
    val isSamsung: Boolean
    val sdk: Int
}

sealed interface Route {
    data object Tabs : Route
    data class Detail(val id: Long) : Route
    data object Help : Route
    data object Rights : Route
    data object Signs : Route
    data object Settings : Route
    data object Fix : Route
    data object Capture : Route
    data object AppIcon : Route
    data object LockSetup : Route
    data object About : Route
    data object Licences : Route
    data object Trusted : Route
    data object Words : Route
    data object Backup : Route
    data object Language : Route
    data object Guide : Route
    data class GuidePart(val part: Int) : Route
}

class Nav {
    val stack = mutableStateListOf<Route>(Route.Tabs)
    var tab by mutableIntStateOf(0)
    val top: Route get() = stack.last()
    fun go(r: Route) { stack.add(r) }
    fun back(): Boolean { if (stack.size > 1) { stack.removeAt(stack.lastIndex); return true }; if (tab != 0) { tab = 0; return true }; return false }
    /** Turns the page: the one showing is replaced, so Back doesn't walk through every page again. */
    fun swap(r: Route) { stack[stack.lastIndex] = r }
    fun home() { while (stack.size > 1) stack.removeAt(stack.lastIndex) }
}

class LockGate { var locked by mutableStateOf(false) }

@Composable
fun CallGuardRoot(store: Store, platform: Platform, gate: LockGate, nav: Nav, showOpening: Boolean) {
    val s by store.settings.collectAsState()
    CallGuardTheme(s.theme, s.textSize.scale, s.reduceMotion) {
        val p = LocalPalette.current
        var opening by rememberSaveable { mutableStateOf(showOpening) }
        var health by remember { mutableStateOf(platform.health()) }
        val refresh = { health = platform.health() }
        LifecycleResumeEffect(Unit) { health = platform.health(); onPauseOrDispose { } }
        Box(Modifier.fillMaxSize().background(p.bg)) {
            when {
                opening -> Opening(s.appTitle, onDone = { opening = false })
                !s.onboarded -> Setup(store, platform, health, refresh)
                gate.locked && s.hasPin -> LockScreen(s, platform) { gate.locked = false }
                else -> Main(store, platform, nav, health, refresh)
            }
        }
    }
}

@Composable
private fun Main(store: Store, platform: Platform, nav: Nav, health: Health, refresh: () -> Unit) {
    val s by store.settings.collectAsState()
    BackHandler(enabled = nav.stack.size > 1 || nav.tab != 0) { nav.back() }
    AnimatedContent(
        targetState = nav.top,
        transitionSpec = {
            val forward = nav.stack.size > 1 && targetState != Route.Tabs
            (slideInHorizontally(tween(260)) { if (forward) it / 5 else -it / 5 } + fadeIn(tween(220))) togetherWith (slideOutHorizontally(tween(220)) { if (forward) -it / 8 else it / 8 } + fadeOut(tween(160)))
        },
        label = "route",
    ) { route ->
        Box(Modifier.fillMaxSize()) {
            when (route) {
                Route.Tabs -> if (s.simpleMode) SimpleHome(store, platform, nav, health) else Tabs(store, platform, nav, health, refresh)
                is Route.Detail -> DetailScreen(store, platform, nav, route.id)
                Route.Help -> HelpScreen(platform, nav, showBar = true)
                Route.Rights -> RightsScreen(nav)
                Route.Signs -> SignsScreen(nav)
                Route.Settings -> SettingsScreen(store, platform, nav, health, showBar = true)
                Route.Fix -> FixScreen(store, platform, nav, health, refresh)
                Route.Capture -> CaptureScreen(store, platform, nav, health, refresh)
                Route.AppIcon -> AppIconScreen(store, platform, nav)
                Route.LockSetup -> ChangePinScreen(store, platform, nav)
                Route.About -> AboutScreen(platform, nav)
                Route.Licences -> LicencesScreen(nav)
                Route.Trusted -> TrustedScreen(store, platform, nav)
                Route.Words -> WordsScreen(store, nav)
                Route.Backup -> BackupScreen(store, platform, nav)
                Route.Language -> LanguageScreen(platform, nav)
                Route.Guide -> GuideScreen(store, nav)
                is Route.GuidePart -> GuidePartScreen(store, platform, nav, route.part)
            }
        }
    }
}

@Composable
private fun Tabs(store: Store, platform: Platform, nav: Nav, health: Health, refresh: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            when (nav.tab) {
                0 -> CallsTab(store, platform, nav, health)
                1 -> EvidenceTab(store, platform, nav)
                2 -> HelpScreen(platform, nav, showBar = false)
                else -> SettingsScreen(store, platform, nav, health, showBar = false)
            }
        }
        BottomBar(nav.tab) { nav.tab = it }
    }
}

private data class TabItem(val labelId: Int, val on: ImageVector, val off: ImageVector)

private val tabItems = listOf(
    TabItem(R.string.tab_calls, Icons.Filled.Call, Icons.Outlined.Call),
    TabItem(R.string.tab_evidence, Icons.Filled.Gavel, Icons.Outlined.Gavel),
    TabItem(R.string.tab_help, Icons.Filled.SupportAgent, Icons.Outlined.SupportAgent),
    TabItem(R.string.tab_settings, Icons.Filled.Settings, Icons.Outlined.Settings),
)

/** Docked to the bottom edge: full width, solid, icon over label, pill behind the selected icon. */
@Composable
fun BottomBar(selected: Int, onSelect: (Int) -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxWidth().background(p.surface)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(p.line))
        Row(Modifier.fillMaxWidth().navigationBarsPadding().height(76.dp), verticalAlignment = Alignment.CenterVertically) {
            tabItems.forEachIndexed { i, t ->
                val on = i == selected
                val label = Str.t(t.labelId)
                Column(
                    Modifier.weight(1f).height(76.dp).testTag("tab_$i")
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onSelect(i) },
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
                ) {
                    Box(Modifier.width(64.dp).height(34.dp).clip(CircleShape).background(if (on) p.accentSoft else androidx.compose.ui.graphics.Color.Transparent), contentAlignment = Alignment.Center) {
                        Icon(if (on) t.on else t.off, label, tint = if (on) p.accent else p.inkSoft, modifier = Modifier.size(24.dp))
                    }
                    Text(label, style = Type.smallMedium.copy(fontSize = Type.smallMedium.fontSize * 0.9f), color = if (on) p.ink else p.inkSoft, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
                }
            }
        }
    }
}
