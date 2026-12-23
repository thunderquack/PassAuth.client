# PassAuth

PassAuth consists of a native Android passport scanner and a planned internet-accessible ASP.NET Core 11 verification backend.

- `android/`: MRZ recognition, NFC access, PACE/BAC and passport data acquisition.
- `backend/` (planned): independent Passive Authentication and Chip Authentication verification, session management and HTTPS API.

No Telegram bot, Mini App or Telegram Serverless integration is used.

The Android app currently reads passport data but does not prove document authenticity. Never treat NFC reading or client-side status as cryptographic verification.

## Android APK

Build with `pwsh ./build-apk-docker.ps1` on Windows or `./build-apk-docker.sh` on Linux. See `docs/ANDROID-BUILD.md`.

## License

PolyForm Noncommercial License 1.0.0. Commercial use requires a separate license. See LICENSE and COMMERCIAL-LICENSE.md.