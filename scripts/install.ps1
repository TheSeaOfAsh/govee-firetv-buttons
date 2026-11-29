# Installs the app on the Fire TV and turns it on. Keeps any other accessibility services (e.g. a launcher's).
#   .\scripts\install.ps1 -Device 192.168.1.50            # first time; the address is remembered
#   .\scripts\install.ps1 -Apk .\HDMIButtons-1.0.0.apk     # a specific APK
param([string]$Device, [string]$Apk)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\env.ps1"
$Device = Resolve-FireTv $Device
if (-not $Apk) { $Apk = Find-Apk }

function Invoke-Adb {
    $out = & adb -s $Device @args
    if ($LASTEXITCODE -ne 0) { throw "adb $($args -join ' ') failed: $out" }
    $out
}

"Installing $Apk on $Device"
Invoke-Adb install -r $Apk | Out-Host

# Must happen before the app process first starts: log access is applied at process start.
"Granting log access (READ_LOGS)"
Invoke-Adb shell pm grant $Package android.permission.READ_LOGS | Out-Null

# Add our service next to the existing ones instead of replacing the list.
$current = ((Invoke-Adb shell settings get secure enabled_accessibility_services) -join '').Trim()
$entries = @()
if ($current -and $current -ne 'null') { $entries = @($current -split ':' | Where-Object { $_ }) }
if ($entries -notcontains $ServiceComponent) {
    # Fire OS pre-starts newly installed apps, possibly before the grant above; restart the app so it
    # gets log access. Only safe while the service isn't enabled (force-stop would disable it).
    Invoke-Adb shell am force-stop $Package | Out-Null
    $entries += $ServiceComponent
    "Enabling the background service"
    Invoke-Adb shell settings put secure enabled_accessibility_services ($entries -join ':') | Out-Null
} else {
    "Background service already enabled"
}
Invoke-Adb shell settings put secure accessibility_enabled 1 | Out-Null
# Exempt from battery saving so Fire OS doesn't stop it.
Invoke-Adb shell dumpsys deviceidle whitelist "+$Package" | Out-Null

Start-Sleep -Seconds 2
""
$status = Invoke-HdmiCommand $Device 'STATUS'
$status -split ' \| ' | Select-Object -First 3
""
if ($status -match 'log access=active') {
    "Next: .\scripts\configure.ps1 (once) to give it your Govee API key."
} else {
    Write-Host 'Log access is not active yet, so button presses will not be seen. Reboot the Fire TV (Settings > My Fire TV > Restart) and check again with .\scripts\status.ps1' -ForegroundColor Yellow
}
