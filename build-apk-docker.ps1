# Build an Android debug APK without a local Android SDK or Java installation.
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    docker buildx build --file docker/android-apk.Dockerfile --target export --output "type=local,dest=./dist/android-apk" .
    if ($LASTEXITCODE -ne 0) { throw "Docker APK build failed: $LASTEXITCODE" }
    $apk = Join-Path $PSScriptRoot 'dist/android-apk/out/passauth-debug.apk'
    if (-not (Test-Path $apk)) { throw "APK missing: $apk" }
    Write-Host "APK ready: $apk"
} finally {
    Pop-Location
}
