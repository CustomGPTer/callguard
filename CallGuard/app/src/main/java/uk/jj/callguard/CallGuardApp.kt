// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard

import android.app.Application
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import uk.jj.callguard.data.Store
import uk.jj.callguard.data.Vault

class CallGuardApp : Application() {
    private var opened: Store? = null
    private var openedVault: Vault? = null
    override fun onCreate() { super.onCreate(); Str.init(this) }

    /** The one store for the app. Settable so tests can supply their own. */
    var store: Store
        get() = opened ?: synchronized(this) { opened ?: Store.open(this).also { opened = it } }
        set(v) { opened = v }
    var vault: Vault
        get() = openedVault ?: synchronized(this) { openedVault ?: Vault.open(this).also { openedVault = it } }
        set(v) { openedVault = v }
}

/** Switches the home-screen name and icon by turning one launcher entry on and the rest off. */
object LauncherSwitcher {
    val icons = listOf("shield", "wave", "notes")
    val names = listOf("callguard", "notes", "tools")

    /** The name as the home screen shows it, which follows the phone's own language. */
    fun label(name: String): String = Str.phone(when (name) { "notes" -> R.string.label_notes; "tools" -> R.string.label_tools; else -> R.string.label_callguard })

    fun apply(context: Context, icon: String, name: String) {
        val pm = context.packageManager
        val pkg = context.packageName
        pm.setComponentEnabledSetting(ComponentName(pkg, "$pkg.L_${icon}_$name"), PackageManager.COMPONENT_ENABLED_STATE_ENABLED, PackageManager.DONT_KILL_APP)
        for (i in icons) for (n in names) {
            if (i == icon && n == name) continue
            pm.setComponentEnabledSetting(ComponentName(pkg, "$pkg.L_${i}_$n"), PackageManager.COMPONENT_ENABLED_STATE_DISABLED, PackageManager.DONT_KILL_APP)
        }
    }
}
