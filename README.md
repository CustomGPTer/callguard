<p align="center"><img src="screens/callguard-icon.svg" width="96" height="96" alt="CallGuard icon"></p>

<h1 align="center">CallGuard</h1>

<p align="center"><b>Keep proof of scam calls.</b><br>A free Android app. No adverts, no tracking, no internet access.</p>

<p align="center"><a href="https://torusapps.com/callguard/"><b>Download CallGuard APK</b></a> &nbsp;·&nbsp; <a href="https://torusapps.com/apps/">All Torus apps</a> &nbsp;·&nbsp; <a href="https://torusapps.com/callguard/privacy/">Privacy policy</a></p>

<p align="center"><img src="screens/callguard-1.webp" width="220" alt="CallGuard screen 1"> <img src="screens/callguard-2.webp" width="220" alt="CallGuard screen 2"> <img src="screens/callguard-3.webp" width="220" alt="CallGuard screen 3"></p>

## Open source

CallGuard is free and open source under the [GNU GPL version 3](LICENSE), with the additional terms in [NOTICE](NOTICE). Anyone can read the code, check what it does and build it themselves.

- **Source code:** the [`CallGuard/`](CallGuard/) folder.
- **How it is secured:** [SECURITY.md](SECURITY.md) explains what it protects against and how.
- **Every release is checked:** the [Verify release](../../actions/workflows/verify.yml) workflow builds CallGuard from this code and confirms the published APK matches it file for file (apart from its signature).
- **Forks are welcome,** but they must keep the credit "Based on CallGuard by Jonathan Jackson – torusapps.com" in their About screen, use their own name and icon, and stay under GPL-3.0.
- **Questions and ideas:** [Torus Apps community](https://github.com/CustomGPTer/torus-community/discussions).

### Build it yourself

JDK 21 and the Android SDK:

```
cd CallGuard
echo "sdk.dir=/path/to/android-sdk" > local.properties
./gradlew :app:assembleRelease
python3 ../.github/verify_apk.py CallGuard.apk app/build/outputs/apk/release/app-release-unsigned.apk
```

Without the signing files the build is left unsigned. The last line compares your build with an APK downloaded from torusapps.com or the Releases page.

The speech engine is whisper.cpp (MIT), built from `app/src/main/cpp/` with Android NDK 27.2.12479018.

## About CallGuard

CallGuard silently keeps a locked copy of calls from scammers and fraudsters, for elderly and vulnerable people. It writes each call down on the phone, highlights what scammers say, and makes an evidence pack for Report Fraud, the police or your bank. Encrypted and fingerprinted. No internet permission.

### Keeping calls

- **Silent:** No beep, no tone, no message. The caller can't tell.
- **Its own recorder, on every phone:** Records through the microphone and turns the speaker on for you, on calls you take and calls you make. It checks the speaker really came on and tries again if it didn't. Many phones' own recorders, including newer Samsung and Pixel phones, now announce the recording; CallGuard never does.
- **Not through earphones or Bluetooth:** CallGuard can't hear the other person through earphones, a headset, a car kit or Bluetooth hearing aids. Take the call on the phone's own speaker.
- **Family calls stay private:** With "numbers not in my contacts", calls from saved contacts aren't recorded at all.
- **You choose which calls:** Numbers not in your contacts, every call, or only when you ask.
- **Tells you if something's wrong:** If a call couldn't be recorded, came out silent or may only have your side of it, CallGuard says so and how to fix it.
- **Earlier recordings:** Can bring in call recordings already on the phone, from before CallGuard was set up.

### Spotting scams

- **Written down on the phone:** A speech engine inside the app writes each call down, with times. Tap a line to hear that part.
- **Warning signs in red:** Over 200 things scammers say, from "safe account" and "the code we sent" to "if the bank asks", with a plain explanation of each trick. A call is only flagged for a strong sign or several kinds of weaker one, so ordinary calls that say "urgent" aren't.
- **Your own warning words:** Add your bank's name or a word a scammer used before.
- **What to do now:** Hang up, wait, call 159, report it. Every step in plain words, with the numbers to call.

### Evidence

- **Fingerprinted:** A SHA-256 fingerprint is taken the moment a call is kept. Check it any time to show the recording hasn't been changed.
- **Evidence pack:** A PDF report of the call, what was said and the warning signs, with the original recording and its fingerprint, ready for Report Fraud, the police or your bank.
- **People you trust:** Up to three. Send them the evidence pack, or a text asking them to ring you, in one tap.
- **Report and block:** Call Report Fraud or open its website, and block the number, from every call.

### Made for everyone

- **Built-in user guide:** Six short parts with pictures: how to get both voices, how to test it on your phone, and what to do if something isn't right. Also at [torusapps.com/callguard/guide](https://torusapps.com/callguard/guide/).
- **Simple layout:** One calm screen with big buttons and three writing sizes. Tabs and extra options are there if you want them.
- **Light or dark:** Follows your phone, or choose.
- **Backups:** Password-locked backups of every call, saved anywhere you like, including Google Drive, with an optional automatic daily copy.
- **Eleven languages:** English, French, Spanish, German, Italian, Portuguese (Brazil), Russian, Turkish, Hindi, Indonesian and Simplified Chinese. It follows your phone, or pick one in Settings.

> **Please read before you download:** Recording calls is covered by UK law. Only record your own calls. [What the law says](https://torusapps.com/law/#callguard).

## Download the CallGuard APK

- **Official download:** [torusapps.com/callguard](https://torusapps.com/callguard/), where you confirm you have read the note above before the APK downloads.
- **Needs:** Android 10 or later. **Works on:** phones, tablets, foldables.
- **Updates:** the free [Torus Apps](https://torusapps.com/torusapps/) app installs every Torus app and keeps them up to date.

## Privacy

| Adverts | Trackers | Internet access |
| :---: | :---: | :---: |
| None | None | No |

Full details: [privacy policy](https://torusapps.com/callguard/privacy/) and [terms of use](https://torusapps.com/callguard/terms/).

---

CallGuard is developed by Jonathan Jackson and is one of the free Android apps at [Torus Apps](https://torusapps.com/), all with no adverts and no tracking. Questions: [hello@torusapps.com](mailto:hello@torusapps.com).

If it's useful to you, you can [buy me a coffee](https://torusapps.com/coffee?from=github). Even one helps, and nothing is ever locked.
