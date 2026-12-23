# PassAuth

Telegram Serverless + vanilla JS Mini App + Kotlin Android companion application.

Flow: Mini App calls createSession on Telegram Serverless, then directly opens passauth://scan?session=<id>. Android reads the ID but scanning and secure result delivery remain unimplemented.

## Setup
1. Enable Serverless for your bot in @BotFather.
2. Run npm install and npx tgcloud login locally using the separate CLI token.
3. Run npx tgcloud push and then npx tgcloud migrate. Register the displayed Mini App HTTPS URL in @BotFather.
4. Open android/ in Android Studio and install the app.

No deployment has been performed. There is no passport authentication yet.
See docs/ARCHITECTURE.md and AGENTS.md.

## License
PassAuth is licensed under PolyForm Noncommercial License 1.0.0. Commercial use requires a separate written license from Egor Ivanov. See LICENSE and COMMERCIAL-LICENSE.md.


## Android APK builds
GitHub Actions builds a downloadable debug APK. For local builds run pwsh ./build-apk.ps1 (Windows) or ash ./build-apk.sh (Linux/macOS). See docs/ANDROID-BUILD.md.


## Docker APK build (no local SDK required)
Run pwsh ./build-apk-docker.ps1 on Windows or ash ./build-apk-docker.sh on Linux. Output: dist/android-apk/out/passauth-debug.apk.

