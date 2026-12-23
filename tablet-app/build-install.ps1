# ============================================================
# picture-phone tablet app: one-shot build + install workflow
# Usage:
#   powershell -ExecutionPolicy Bypass -File build-install.ps1            # build + install + launch
#   powershell -ExecutionPolicy Bypass -File build-install.ps1 -InstallOnly  # install existing apk only
# ============================================================
param([switch]$InstallOnly)

$ErrorActionPreference = "Stop"
$root = Split-Path -Parent $MyInvocation.MyCommand.Path

# Fixed local toolchain (JAVA_HOME in user env may be stale; wrapper download
# hangs behind restricted network, so use the local gradle binary + offline deps)
$env:JAVA_HOME = "D:\videotel-env\jdk-17.0.21.1+2"
$env:GRADLE_USER_HOME = "D:\videotel-env\gradle-home"
$gradle = "D:\videotel-env\gradle-8.7\bin\gradle.bat"
$adb = "D:\videotel-env\platform-tools\adb.exe"
$pkg = "com.family.videotel"
$apk = Join-Path $root "app\build\outputs\apk\debug\app-debug.apk"

if (-not $InstallOnly) {
    Write-Host "== [1/3] Build =="
    & $gradle -p $root :app:assembleDebug --offline --console=plain
    if ($LASTEXITCODE -ne 0) { throw "Build FAILED" }
}

Write-Host "== [2/3] Install =="
$devList = & $adb devices
if (-not ($devList | Select-String "device`$")) { throw "No device connected (adb devices)" }
& $adb install -r $apk
if ($LASTEXITCODE -ne 0) { throw "Install FAILED" }

Write-Host "== [3/3] Launch photo wall =="
& $adb shell monkey -p $pkg -c android.intent.category.LAUNCHER 1 | Out-Null
Write-Host "DONE: built, installed and launched."
