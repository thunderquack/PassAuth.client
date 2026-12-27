# PassAuth - Coding Agent Instructions

## Purpose

PassAuth is a native Android electronic passport scanner and a planned internet-accessible ASP.NET Core 11 verification service.

## Layout

- android/: Kotlin Android companion app.
- backend/: future ASP.NET Core 11 verification API.
- docs/: design notes and build instructions.

## Rules

1. All code comments and technical documentation must be in English.
2. Keep Android and backend separated in the same repository.
3. No Telegram bot, Mini App or Telegram Serverless integration.
4. Never equate MRZ OCR, NFC connectivity, or a client boolean to passport authenticity.
5. Never put passport number, MRZ, DG1, DG2, SOD, face images, biometrics, credentials or tokens into URLs, logs or diagnostic messages.
6. Any proof must be authenticated, bound to one short-lived session and protected from replay. Never trust a client-supplied verified flag.
7. Backend verification must validate EF.SOD, signed DG hashes, signer chain against trustworthy CSCA anchors, and server-controlled Chip Authentication where supported. Fail closed.
8. Do not claim passport verified without completing cryptographic verification.
9. Never commit identity documents, keys or APK signing secrets.
10. Prefer tests and incremental changes, and never deploy without explicit instruction.
11. Do not prefix private field names with underscores; use camelCase names instead (for example, `refreshCancellation`).

## Current phase

Android reads MRZ and passport data through PACE/BAC and uploads the original data groups to the ASP.NET Core server. For supported ECDH Chip Authentication suites, the server creates an ephemeral terminal public-key challenge and Android sends it to the chip through the still-open JMRTD NFC session. The server then sends a one-time Secure Messaging probe through Android and verifies the returned response MAC. Passive Authentication and CSCA validation are planned for a later phase.

## Licensing

PolyForm Noncommercial License 1.0.0. Commercial use requires a separate written license. Preserve license notices in new files.
