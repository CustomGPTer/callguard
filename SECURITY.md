# CallGuard security

This page explains how CallGuard keeps call recordings private and trustworthy, in plain terms, with pointers to the code so anyone can check it.

## No internet

CallGuard has no internet permission, so recordings and transcripts cannot be sent anywhere by the app. Calls are written down on the phone by whisper.cpp (MIT licence) with its speech model bundled in the app (`app/src/main/cpp/`, `assets/speech/`).

## What CallGuard keeps

- Recordings and transcripts are encrypted with AES-GCM using a key held in Android Keystore.
- A SHA-256 fingerprint is taken the moment a call is kept, so you can show a recording hasn't been changed.
- Backups are locked with a password you choose (key stretched with PBKDF2-HMAC-SHA256) and saved only where you pick.
- An optional fingerprint or PIN lock guards the app, screens are hidden from screenshots, and Android backup is switched off.

## Permissions

Microphone and phone state (to record calls), call log and contacts (to know which calls to keep), an accessibility service (to know when a call starts on phones that need it), audio files (to bring in older recordings), notifications, starting after a restart, and fingerprint (optional). No adverts, trackers or analytics.

## Check the APK matches this code

Every release is checked automatically: the **Verify release** workflow builds CallGuard from this source and compares every file inside the published APK with its own build. The only files allowed to differ are the signature files, which only the original signing key can make, and Android's start-up speed hints in `assets/dexopt/`, which the build tools write slightly differently on each machine. You can run the same check yourself with `.github/verify_apk.py`.

## Reporting a problem

If you find a security problem, please email **hello@torusapps.com** with "CallGuard security" in the subject, rather than opening a public issue. Reports are read by the developer, and confirmed issues are fixed and credited (with your permission) on torusapps.com.
