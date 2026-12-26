# PassAuth

PassAuth consists of a native Android passport scanner and a verification server.

- `android/`: passport photo capture, NFC access, PACE/BAC and passport data acquisition. MRZ OCR runs in the server's private OCR container.
- `server/`: verification sessions and HTTPS API.

The Android app reads passport data, sends a server-generated ECDH Chip Authentication public-key challenge to the chip while the NFC session is open, and relays a one-time Secure Messaging probe response back to the server for MAC verification. Passive Authentication and CSCA validation are planned for a later phase. NFC reading and client-reported stages are not proof of authenticity.

## Android APK

Build with `pwsh ./build-apk-docker.ps1` on Windows or `./build-apk-docker.sh` on Linux. See `docs/ANDROID-BUILD.md`.

## License

PolyForm Noncommercial License 1.0.0. Commercial use requires a separate license. See LICENSE and COMMERCIAL-LICENSE.md.
