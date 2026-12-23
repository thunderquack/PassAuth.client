# PassAuth - Coding Agent Instructions

## Purpose
PassAuth is a Telegram Mini App that directly launches an Android companion app for electronic passport scanning. Android will eventually recognize MRZ, read NFC chip data and verify authenticity. Telegram Serverless stores the verification session. External relying-party callbacks are intentionally out of scope.

A legitimate chip does not by itself prove the presenter is the legitimate document holder.

## Layout
- miniapp/: plain HTML, CSS and JavaScript. No frontend framework or bundler.
- android/: Kotlin Android companion app.
- tgcloud/: Telegram Serverless endpoints, bot handlers and SQLite schema.
- docs/: design notes, protocol and risks.

## Rules
1. All code comments and technical documentation must be in English.
2. Keep the three components separate under one repository.
3. Launch Android directly from Mini App using an Android deep link, never through the backend.
4. Telegram Serverless endpoints must be called from the authenticated Mini App, not directly from Android.
5. Result return from Android is NOT_IMPLEMENTED. Do not invent a secure return channel or claim a verified passport.
6. Do not equate MRZ OCR, NFC connectivity, or a client boolean to passport authenticity.
7. Do not place passport number, MRZ, DG1, DG2, SOD, face images, biometrics, or auth credentials into URLs, logs or Telegram messages.
8. Any future proof must be authenticated, bound to one short-lived session and protected from replay. Never trust a client-supplied verified flag.
9. Bind Serverless session queries to the verified Telegram user from ctx.initData.user.
10. Future cryptographic checks must verify EF.SOD, signer chain against trustworthy CSCA anchors, and AA or CA for chip cloning resistance where supported. Fail closed and report unsupported features explicitly.
11. Keep external application callbacks as NOT_IMPLEMENTED.
12. Never commit Telegram secrets, identity documents, keys or APK signing secrets.
13. Prefer tests and incremental changes, and never deploy without explicit instruction.

## Current phase
This is scaffolding only. No MRZ camera OCR, NFC, Passive Authentication, CSCA validation, AA/CA, secure return transport or verified result is implemented.

## Licensing
Project-owned code is released under PolyForm Noncommercial License 1.0.0. Commercial use requires a separate written license from Egor Ivanov. Preserve license notices in new files and respect third-party dependency licenses.

