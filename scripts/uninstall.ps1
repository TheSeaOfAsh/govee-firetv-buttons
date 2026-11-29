# Removes the app and only its own accessibility entry; other services (e.g. a launcher's) stay.
param([string]$Device)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\env.ps1"
$Device = Resolve-FireTv $Device

$current = ((& adb -s $Device shell settings get secure enabled_accessibility_services) -join '').Trim()
$entries = @()
if ($current -and $current -ne 'null') { $entries = @($current -split ':' | Where-Object { $_ -and $_ -ne $ServiceComponent }) }
if ($entries.Count -gt 0) {
    & adb -s $Device shell settings put secure enabled_accessibility_services ($entries -join ':') | Out-Null
} else {
    & adb -s $Device shell settings delete secure enabled_accessibility_services | Out-Null
    & adb -s $Device shell settings put secure accessibility_enabled 0 | Out-Null
}
& adb -s $Device shell dumpsys deviceidle whitelist "-$Package" | Out-Null
& adb -s $Device uninstall $Package
"Accessibility services now: " + ((& adb -s $Device shell settings get secure enabled_accessibility_services) -join '')
