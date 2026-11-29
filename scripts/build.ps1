# Runs the unit tests and builds app\build\outputs\apk\debug\app-debug.apk
#   -Clean  stops running Gradle daemons and rebuilds everything from scratch
param([switch]$Clean)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\env.ps1"
if (-not $jdk -or -not (Test-Path (Join-Path $androidRoot 'Sdk\platforms\android-35'))) {
    throw "Build tools not found under $androidRoot - run scripts\setup-tools.ps1 first"
}
Push-Location $projectRoot
try {
    $tasks = @('testDebugUnitTest', 'assembleDebug')
    if ($Clean) {
        & $Gradle --stop | Out-Host
        $tasks = @('clean') + $tasks
    }
    & $Gradle @tasks
    if ($LASTEXITCODE -ne 0) { throw "Gradle build failed (exit $LASTEXITCODE)" }
    "APK: $Apk"
} finally {
    Pop-Location
}
