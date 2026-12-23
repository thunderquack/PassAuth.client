# Android build

## GitHub Actions
The workflow at `.github/workflows/android.yml` builds a debug APK on changes to `android/` or by manual workflow dispatch. Download the `passauth-debug-apk` artifact from the Actions run. No signing secrets are needed for a debug APK.

## Local build on Windows
Install Android SDK 35 (including build-tools 35.0.0) and JDK 17. Then run from the repository root:

```powershell
pwsh ./build-apk.ps1
```

Alternatively run `cd android; .\gradlew.bat :app:assembleDebug`.

## Local build on Linux/macOS
With JDK 17 and Android SDK installed:

```bash
bash ./build-apk.sh
```

APK output: `android/app/build/outputs/apk/debug/app-debug.apk`.

The Gradle Wrapper downloads Gradle 8.11.1 on first use. This debug APK is intended for local testing, not Play Store distribution. The current Android app is only a deep-link placeholder.
