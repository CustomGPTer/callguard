// SPDX-License-Identifier: GPL-3.0-only
// CallGuard – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.callguard.logic

import uk.jj.callguard.data.Line

/**
 * Things scammers say, grouped by the trick they belong to. Based on UK Finance, Stop Scams UK and police guidance.
 *
 * Each group has strong signs, which a genuine caller almost never says ("move your money to a safe account",
 * "read me the code"), and weaker ones that are also heard in ordinary calls ("right now", "password", "refund").
 * A call is only called a likely scam when it has a strong sign, or weaker signs of more than one kind, so an
 * ordinary call from the surgery or the plumber isn't flagged for saying "urgent" or "right now".
 */
object Flags {

    data class Group(val key: String, val title: String, val why: String, val strong: List<String>, val weak: List<String>) {
        val phrases: List<String> get() = strong + weak
    }

    val groups = listOf(
        Group("bank", "Pretending to be your bank", "Your bank will never ask you to move money to keep it safe. A \"safe account\" is always a scam.",
            strong = listOf(
                "safe account", "move your money", "account has been compromised", "account is compromised", "account's been compromised", "your card has been cloned",
                "card has been cloned", "account has been hacked", "move it to a new account",
            ),
            weak = listOf(
                "secure account", "fraud team", "fraud department", "security team", "security department", "suspicious activity",
                "suspicious transaction", "suspicious transactions", "suspicious payment", "suspicious payments", "suspicious activities", "unusual activity", "move the money", "transfer your money",
                "transfer the money", "protect your money", "your savings", "move your savings", "money laundering", "cloned", "freeze your account",
                "approve the payment", "approve it", "banking app", "authorise the payment",
            )),
        Group("codes", "Asking for codes or details", "No real bank, police officer or company will ask for your PIN, password or a code sent to your phone.",
            strong = listOf(
                "the code we sent", "code we've sent", "code we have sent", "code you've received", "code you have received", "read me the code",
                "read out the code", "tell me the code", "give me the code", "read me the numbers", "long number on your card",
                "three digits on the back", "3 digits on the back", "tell me your pin", "your full pin",
            ),
            weak = listOf(
                "one time passcode", "one-time passcode", "one time password", "one-time password", "verification code", "security code",
                "your pin number", "your pin", "pin number", "password", "card details", "card number", "sort code", "account number", "mother's maiden name",
                "card reader",
            )),
        Group("pay", "Unusual ways to pay", "Gift cards, vouchers, cryptocurrency and transfers to new accounts are how scammers take money, because it can't be got back.",
            strong = listOf(
                "buy gift cards", "buy some gift cards", "pay in gift cards", "pay with gift cards", "pay by gift card", "gift card numbers",
                "scratch off", "bitcoin machine", "bitcoin atm", "crypto atm", "upfront fee", "up front fee",
            ),
            weak = listOf(
                "gift card", "gift cards", "voucher", "vouchers", "itunes", "apple card", "google play", "steam card", "amazon card",
                "bitcoin", "crypto", "cryptocurrency", "western union", "moneygram", "new account", "new payee", "admin fee",
                "processing fee", "release the money", "release the funds",
            )),
        Group("rush", "Rushing you", "Scammers rush you so you don't stop to think. A genuine caller won't mind you hanging up to check.",
            strong = emptyList(),
            weak = listOf(
                "right now", "immediately", "urgent", "urgently", "straight away", "within the hour", "last chance", "act now",
                "before it's too late", "time is running out", "today only", "as quickly as possible",
            )),
        Group("secret", "Telling you to keep it secret", "\"Don't tell anyone\" and being told what to say to the bank are among the clearest signs of a scam.",
            strong = listOf(
                "don't tell anyone", "do not tell anyone", "don't tell anybody", "do not tell anybody", "don't tell the bank",
                "do not tell the bank", "keep this between us", "the bank staff are involved", "staff are involved", "if the bank asks",
                "if they ask what it's for", "if they ask what it is for", "tell them it's for", "tell them it is for",
                "don't tell the police", "don't tell your family",
            ),
            weak = listOf(
                "don't tell your", "do not tell your", "keep this to yourself", "don't discuss", "don't hang up", "do not hang up",
                "stay on the line", "if anyone asks",
            )),
        Group("threat", "Threats and authority", "HMRC, the police and the courts don't phone to demand payment or threaten arrest.",
            strong = listOf(
                "warrant for your arrest", "arrest warrant", "you will be arrested", "you'll be arrested", "you are going to be arrested",
                "national insurance number has been suspended", "your national insurance number is suspended",
            ),
            weak = listOf(
                "hmrc", "tax refund", "unpaid tax", "arrest", "warrant", "police officer", "detective", "national insurance number",
                "national insurance", "court", "bailiff", "bailiffs", "prosecution", "legal action", "illegal activity", "press one",
                "press 1", "suspended",
            )),
        Group("remote", "Getting into your phone or computer", "Never install an app or share your screen because a caller asked you to.",
            strong = listOf(
                "anydesk", "any desk", "teamviewer", "team viewer", "quick support", "rustdesk", "ultraviewer", "your computer has a virus",
                "your computer has been hacked", "your internet will be cut off", "your broadband will be cut off", "access your computer",
            ),
            weak = listOf(
                "remote access", "download an app", "install an app", "download the app", "screen share", "share your screen",
                "go to your computer", "access to your computer", "your router", "microsoft", "your ip address",
            )),
        Group("courier", "Sending someone to you", "No bank or police force sends a courier to collect cards, cash or valuables.",
            strong = listOf(
                "collect your card", "collect the card", "collect your cards", "send a courier", "courier will collect", "courier to collect",
                "hand it to the courier", "give it to the courier", "buy gold", "put your card in an envelope",
            ),
            weak = listOf("courier", "send someone round", "withdraw cash", "withdraw the cash", "take out cash")),
        Group("prize", "Too good to be true", "Prizes you didn't enter and \"guaranteed\" returns are always scams.",
            strong = listOf("guaranteed return", "guaranteed returns", "guarantee return", "guarantee returns", "release fee", "claim your prize", "pay to claim"),
            weak = listOf(
                "you've won", "you have won", "prize", "lottery", "investment opportunity", "risk free", "risk-free", "compensation",
                "refund", "you've been selected", "approved for a loan", "pre-approved",
            )),
        Group("family", "Pretending to be someone you know", "Scammers pretend to be a grandchild or friend in trouble who needs money fast. Ring them back on the number you already have.",
            strong = emptyList(),
            weak = listOf(
                "lost my phone", "my new number", "this is my new number", "i'm in trouble", "i've been in an accident", "i need money",
                "send me money", "don't tell mum", "don't tell dad", "i've been arrested",
            )),
    )

    /** Your own words show under this heading. */
    const val MINE = "mine"

    data class Hit(val phrase: String, val group: String, val lineIndex: Int, val start: Int, val end: Int, val strong: Boolean = true)

    /** How sure CallGuard is that a call was a scam, from the phrases heard. */
    enum class Level { NONE, CHECK, SCAM }

    /**
     * A strong sign, weaker signs of two or more kinds, or three or more different weaker signs make a likely scam.
     * Anything less is shown quietly as words worth checking, because ordinary calls say them too.
     */
    fun level(hits: List<Hit>): Level = when {
        hits.isEmpty() -> Level.NONE
        hits.any { it.strong } -> Level.SCAM
        hits.map { it.group }.distinct().size >= 2 -> Level.SCAM
        hits.map { it.phrase }.distinct().size >= 3 -> Level.SCAM
        else -> Level.CHECK
    }

    fun level(lines: List<Line>, mine: List<String>): Level = level(find(lines, mine))

    /** Every warning phrase heard in a transcript, in order. Whole words only, ignoring case. */
    fun find(lines: List<Line>, mine: List<String> = emptyList()): List<Hit> {
        val all = groups.flatMap { g -> g.strong.map { Triple(it, g.key, true) } + g.weak.map { Triple(it, g.key, false) } } +
            mine.map { it.trim().lowercase().replace('’', '\'') }.filter { it.length >= 2 }.distinct().map { Triple(it, MINE, true) }
        // Longest first so "don't tell anyone" wins over "don't tell your".
        val sorted = all.sortedByDescending { it.first.length }
        val out = ArrayList<Hit>()
        lines.forEachIndexed { li, line ->
            // Lower-cased one character at a time so positions always line up with the original text.
            val text = String(CharArray(line.text.length) { i -> line.text[i].lowercaseChar().let { c -> if (c == '’' || c == '‘') '\'' else c } })
            val taken = BooleanArray(text.length)
            for ((phrase, g, strong) in sorted) {
                var from = 0
                while (true) {
                    val i = text.indexOf(phrase, from)
                    if (i < 0) break
                    val e = i + phrase.length
                    val okStart = i == 0 || !text[i - 1].isLetterOrDigit()
                    val okEnd = e >= text.length || !text[e].isLetterOrDigit()
                    if (okStart && okEnd && (i until e).none { taken[it] }) {
                        for (k in i until e) taken[k] = true
                        out += Hit(phrase, g, li, i, e, strong)
                    }
                    from = i + 1
                }
            }
        }
        return out.sortedWith(compareBy({ it.lineIndex }, { it.start }))
    }

    /** Hits grouped by trick, strongest and most common first, for the summary card and the report. */
    fun summary(hits: List<Hit>): List<Pair<Group, List<String>>> {
        val mineGroup = Group(MINE, "Your own warning words", "Words you added in Settings.", emptyList(), emptyList())
        return hits.groupBy { it.group }
            .map { (k, hs) -> Triple(groups.firstOrNull { it.key == k } ?: mineGroup, hs.map { it.phrase }.distinct(), hs.any { it.strong }) }
            .sortedWith(compareByDescending<Triple<Group, List<String>, Boolean>> { it.third }.thenByDescending { it.second.size })
            .map { it.first to it.second }
    }
}
