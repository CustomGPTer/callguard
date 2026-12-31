// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.logic

import uk.jj.callguard.R
import uk.jj.callguard.Str

/** UK help numbers and plain-English guidance. Checked December 2026. */
object Help {

    data class Line(val name: String, val number: String, val what: String, val web: String = "")

    val bank get() = Line(Str.t(R.string.your_bank_159), "159", Str.t(R.string.stop_scams_uks_number_it_connects), "https://www.stopscamsuk.org.uk/159")
    val reportFraud get() = Line(Str.t(R.string.report_fraud), "03001232040", Str.t(R.string.the_polices_national_fraud_reporting_service), "https://www.reportfraud.police.uk")
    val scotland get() = Line(Str.t(R.string.police_scotland), "101", Str.t(R.string.if_you_live_in_scotland_report))
    val emergency get() = Line(Str.t(R.string.police_emergency), "999", Str.t(R.string.if_youre_in_danger_someone_is))
    val texts get() = Line(Str.t(R.string.scam_texts), "7726", Str.t(R.string.forward_a_scam_text_to_7726))

    val all get() = listOf(bank, reportFraud, scotland, emergency, texts)

    /** What to do straight after a scam call, in order. */
    val afterCall get() = listOf(
        Str.t(R.string.hang_up_you_dont_have_to),
        Str.t(R.string.dont_call_back_on_any_number),
        Str.t(R.string.wait_five_minutes_or_use_a),
        Str.t(R.string.call_159_to_reach_your_own),
        Str.t(R.string.report_it_to_report_fraud_on),
        Str.t(R.string.keep_this_recording_callguard_has_locked),
        Str.t(R.string.tell_someone_you_trust_scammers_often),
    )

    /** Warning signs worth knowing. Used here and, in a later version, to highlight words in transcripts. */
    val signs get() = listOf(
        Str.t(R.string.they_say_theyre_from_your_bank),
        Str.t(R.string.they_rush_you_or_say_something),
        Str.t(R.string.they_ask_for_a_pin_a),
        Str.t(R.string.they_want_paying_by_gift_cards),
        Str.t(R.string.they_tell_you_not_to_tell),
        Str.t(R.string.they_ask_you_to_install_an),
    )

    /** General position on recording your own calls in the UK. Not legal advice. */
    val rights get() = listOf(
        Str.t(R.string.in_the_uk_you_can_record),
        Str.t(R.string.you_can_give_the_recording_to),
        Str.t(R.string.sharing_it_more_widely_such_as),
        Str.t(R.string.callguard_only_records_calls_on_this),
        Str.t(R.string.this_is_general_information_not_legal),
    )
}
