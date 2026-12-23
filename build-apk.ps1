# Build the Android debug APK from the repository root.
$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$android = Join-Path $root 'android'
$sdkCandidates = @(
    $env:ANDROID_HOME,
    $env:ANDROID_SDK_ROOT,
    (Join-Path $env:LOCALAPPDATA 'Android\Sdk')
) | Where-Object { $_ -and (Test-Path $_) }
if (-not $sdkCandidates) {
    throw 'Android SDK not found. Install Android Studio + Android SDK 35, or set ANDROID_HOME.'
}
$env:ANDROID_HOME = $sdkCandidates[0]
if (-not (Get-Command java -ErrorAction SilentlyContinue) -and -not $env:JAVA_HOME) {
    throw 'JDK 17 not found. Install JDK 17 or set JAVA_HOME.'
}
Push-Location $android
try {
    & .\gradlew.bat --no-daemon :app:assembleDebug
    if ($LASTEXITCODE -ne 0) { throw "Gradle failed with exit code $LASTEXITCODE" }
} finally {
    Pop-Location
}
$apk = Join-Path $android 'app\build\outputs\apk\debug\app-debug.apk'
if (-not (Test-Path $apk)) { throw "APK missing: $apk" }
Write-Host "APK ready: $apk"
