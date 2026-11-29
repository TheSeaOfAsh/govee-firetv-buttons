# Shared setup, dot-sourced by the other scripts. Only build.ps1 needs the JDK/SDK; the rest need just adb.
$androidRoot = Join-Path $env:LOCALAPPDATA 'Android'
$projectRoot = Split-Path $PSScriptRoot -Parent
$BuildApk = Join-Path $projectRoot 'app\build\outputs\apk\debug\app-debug.apk'
$Package = 'io.github.theseaofash.hdmibuttons'
$ServiceComponent = "$Package/.ButtonService"
$DeviceFile = Join-Path $projectRoot '.firetv-device'

if (-not (Get-Command adb -ErrorAction SilentlyContinue)) {
    $sdkAdb = Join-Path $androidRoot 'Sdk\platform-tools'
    if (Test-Path (Join-Path $sdkAdb 'adb.exe')) { $env:Path = "$sdkAdb;$env:Path" }
}

$jdk = Get-ChildItem $androidRoot -Directory -Filter 'jdk-17*' -ErrorAction SilentlyContinue |
    Sort-Object Name -Descending | Select-Object -First 1
if ($jdk) {
    $env:JAVA_HOME = $jdk.FullName
    $env:ANDROID_HOME = Join-Path $androidRoot 'Sdk'
    $env:Path = "$($jdk.FullName)\bin;$env:Path"
}
$localGradle = Join-Path $androidRoot 'gradle-8.11.1\bin\gradle.bat'
$Gradle = if (Test-Path $localGradle) { $localGradle } else { Join-Path $projectRoot 'gradlew.bat' }

# Which Fire TV: -Device, else $env:FIRETV_DEVICE, else the one remembered in .firetv-device.
function Resolve-FireTv([string]$Device) {
    if (-not (Get-Command adb -ErrorAction SilentlyContinue)) {
        throw 'adb not found. Install Android platform-tools (https://developer.android.com/tools/releases/platform-tools) and add it to PATH.'
    }
    if (-not $Device) { $Device = $env:FIRETV_DEVICE }
    if (-not $Device -and (Test-Path $DeviceFile)) { $Device = (Get-Content $DeviceFile -Raw).Trim() }
    if (-not $Device) {
        throw "Which Fire TV? Add -Device <its IP address> (Settings > My Fire TV > About > Network). It's remembered after the first time."
    }
    if ($Device -notmatch ':\d+$') { $Device = "${Device}:5555" }
    & adb connect $Device | Out-Null
    $state = (& adb -s $Device get-state 2>$null | Out-String).Trim()
    if ($state -ne 'device') {
        throw "Can't reach $Device over ADB ($state). Turn on Settings > My Fire TV > Developer options > ADB debugging, and accept the 'Allow debugging' prompt on the TV."
    }
    Set-Content -Path $DeviceFile -Value $Device -Encoding ascii
    return $Device
}

# Sends a command to the app (see AdbReceiver.java) and returns its reply text.
function Invoke-HdmiCommand([string]$Device, [string]$Action, [string[]]$Extras = @()) {
    $out = & adb -s $Device shell am broadcast -f 0x20 -n "$Package/.AdbReceiver" -a "$Package.$Action" @Extras
    $text = ($out | Out-String)
    if ($text -match '(?s)data="(.*)"\s*$') { return $Matches[1] }
    if ($text -match 'Broadcast completed: result=0\s*$') { return '(no reply - is the app installed? run install.ps1)' }
    return $text.Trim()
}

function Find-Apk {
    $kit = Get-ChildItem $projectRoot -Filter '*.apk' -File -ErrorAction SilentlyContinue |
        Sort-Object LastWriteTime -Descending | Select-Object -First 1
    if ($kit) { return $kit.FullName }
    if (Test-Path $BuildApk) { return $BuildApk }
    throw 'No APK found. Put the downloaded HDMIButtons-*.apk next to this folder''s README, or build one with scripts\build.ps1.'
}
