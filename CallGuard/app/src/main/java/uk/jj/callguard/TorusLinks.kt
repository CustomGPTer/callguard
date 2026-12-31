// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard

/** Links to TorusApps.com. CallGuard has no internet access, so these only open the browser or the email app. */
object TorusLinks {
    const val HOME = "https://torusapps.com/"
    const val PAGE = "https://torusapps.com/callguard/"
    const val PRIVACY = "https://torusapps.com/callguard/privacy/"
    const val EMAIL = "hello@torusapps.com"
    val DEVELOPER: String get() = Str.t(R.string.developed_by)
}
