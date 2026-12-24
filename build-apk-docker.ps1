# Build an Android debug APK without a local Android SDK or Java installation.
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    $envFile = Join-Path $PSScriptRoot '.env'
    if (-not (Test-Path $envFile)) { throw 'Missing .env. Copy .env.example to .env and set PASSAUTH_BACKEND_URL.' }
    $configHash = (Get-FileHash $envFile -Algorithm SHA256).Hash
    # Постоянный debug keystore необязателен: без него Gradle создаст временный.
    $keystore = Join-Path $PSScriptRoot '..\secrets\android\debug.keystore'
    $buildArgs = @('buildx', 'build', '--file', 'docker/android-apk.Dockerfile',
        '--target', 'export', '--build-arg', "PASSAUTH_CONFIG_HASH=$configHash",
        '--secret', "id=passauth_env,src=$envFile")
    if (Test-Path $keystore -PathType Leaf) {
        $buildArgs += @('--secret', "id=android_debug_keystore,src=$keystore")
        Write-Host 'Using persistent Android debug keystore.'
    } else {
        Write-Warning 'Persistent Android debug keystore not found; Gradle will use a temporary signing key.'
    }
    $buildArgs += @('--output', 'type=local,dest=./dist/android-apk', '.')
    & docker @buildArgs
    if ($LASTEXITCODE -ne 0) { throw "Docker APK build failed: $LASTEXITCODE" }
    $apk = Join-Path $PSScriptRoot 'dist/android-apk/out/passauth-debug.apk'
    if (-not (Test-Path $apk)) { throw "APK missing: $apk" }
    Write-Host "APK ready: $apk"
} finally {
    Pop-Location
}
