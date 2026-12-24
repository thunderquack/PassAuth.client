# PassAuth

PassAuth consists of a native Android passport scanner and an ASP.NET Core 11 verification backend.

- `android/`: MRZ recognition, NFC access, PACE/BAC and passport data acquisition.
- `server/`: verification sessions and HTTPS API.

No Telegram bot, Mini App or Telegram Serverless integration is used.

The Android app reads passport data and sends a server-generated ECDH Chip Authentication public-key challenge to the chip while the NFC session is open. The server does not yet verify a response under the resulting Secure Messaging channel, so this is not a completed Chip Authentication proof. Passive Authentication and CSCA validation are planned for a later phase. NFC reading and client-reported stages are not proof of authenticity.

## Android APK

Build with `pwsh ./build-apk-docker.ps1` on Windows or `./build-apk-docker.sh` on Linux. See `docs/ANDROID-BUILD.md`.

## License

PolyForm Noncommercial License 1.0.0. Commercial use requires a separate license. See LICENSE and COMMERCIAL-LICENSE.md.
