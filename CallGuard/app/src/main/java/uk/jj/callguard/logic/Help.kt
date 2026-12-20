// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.logic

/** UK help numbers and plain-English guidance. Checked December 2026. */
object Help {

    data class Line(val name: String, val number: String, val what: String, val web: String = "")

    val bank = Line("Your bank (159)", "159", "Stop Scams UK's number. It connects you to most UK banks' own fraud teams, so you know you're speaking to the real bank.", "https://www.stopscamsuk.org.uk/159")
    val reportFraud = Line("Report Fraud", "03001232040", "The police's national fraud reporting service for England, Wales and Northern Ireland (it replaced Action Fraud). You'll get a crime reference number.", "https://www.reportfraud.police.uk")
    val scotland = Line("Police Scotland", "101", "If you live in Scotland, report fraud to Police Scotland on 101.")
    val emergency = Line("Police emergency", "999", "If you're in danger, someone is at your door, or money is being taken right now.")
    val texts = Line("Scam texts", "7726", "Forward a scam text to 7726 (spells SPAM). It's free and helps your network block the sender.")

    val all = listOf(bank, reportFraud, scotland, emergency, texts)

    /** What to do straight after a scam call, in order. */
    val afterCall = listOf(
        "Hang up. You don't have to be polite to a scammer.",
        "Don't call back on any number they gave you.",
        "Wait five minutes, or use a different phone, before you ring anyone. Scammers can keep a landline open and pretend to be the next person you call.",
        "Call 159 to reach your own bank if they asked about money, cards, or your bank details.",
        "Report it to Report Fraud on 0300 123 2040 (Police Scotland on 101 in Scotland).",
        "Keep this recording. CallGuard has locked it and fingerprinted it so you can show it hasn't been changed.",
        "Tell someone you trust. Scammers often say \"don't tell anyone\" for a reason.",
    )

    /** Warning signs worth knowing. Used here and, in a later version, to highlight words in transcripts. */
    val signs = listOf(
        "They say they're from your bank, the police, HMRC, or a delivery company, and ask you to move money \"to keep it safe\".",
        "They rush you, or say something terrible will happen if you don't act now.",
        "They ask for a PIN, a full password, or a code sent to your phone. A real bank never asks for these.",
        "They want paying by gift cards, vouchers, cryptocurrency or a bank transfer to a new account.",
        "They tell you not to tell your family or the bank.",
        "They ask you to install an app so they can \"help\" with your computer or phone.",
    )

    /** General position on recording your own calls in the UK. Not legal advice. */
    val rights = listOf(
        "In the UK you can record your own phone calls for your own use. You don't have to tell the other person.",
        "You can give the recording to the police, Report Fraud, your bank, or a solicitor as evidence of a scam.",
        "Sharing it more widely, such as posting it online, is different. Data protection rules can apply, so don't post recordings publicly.",
        "CallGuard only records calls on this phone, made or taken by the person who uses it. It isn't for recording anyone else's phone.",
        "This is general information, not legal advice. If you're unsure, ask Citizens Advice or a solicitor.",
    )
}
