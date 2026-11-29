# Checks the page closing for the four default buttons without switching the sync box:
# simulates each press (no Govee call), opens that button's App Store page through the public link,
# then checks the screen is back to what it showed before. The Fire TV must be awake, and the pages
# flash up on screen, so run it when nobody is watching.
param([string]$Device, [string[]]$Buttons = @('prime', 'netflix', 'disney', 'peacock'))
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\env.ps1"
$Device = Resolve-FireTv $Device

# Asleep, Fire OS ignores the Back key, so the result would mean nothing (and waking it turns the TV on).
$awake = (& adb -s $Device shell dumpsys power | Select-String 'mWakefulness=Awake') -ne $null
if (-not $awake) { throw 'The Fire TV is asleep - wake it (any remote button) and run the self-test again.' }

$links = @{
    prime   = 'amzn://apps/android?p=com.amazon.firebat'
    netflix = 'amzn://apps/android?asin=B00OGRMULA'
    disney  = 'amzn://apps/android?asin=B07Y8SJGCV'
    peacock = 'amzn://apps/android?asin=B08BG9MPT9'
}
function Get-TopActivity {
    $hit = & adb -s $Device shell dumpsys activity activities | Select-String 'ResumedActivity: ActivityRecord\{\S+ u0 (\S+)' | Select-Object -First 1
    if ($hit) { $hit.Matches[0].Groups[1].Value } else { '(none)' }
}

$before = Get-TopActivity
if ($before -match 'venezia|UsbDebugging') { throw "Something is already open on the TV ($before) - close it first." }
"On screen before the test: $before"
$pass = 0
foreach ($b in $Buttons) {
    Invoke-HdmiCommand $Device 'SIMULATE' @('--es', 'button', $b) | Out-Null
    & adb -s $Device shell am start -a android.intent.action.VIEW -d "'$($links[$b])'" | Out-Null
    Start-Sleep -Seconds 3
    $top = Get-TopActivity
    $ok = $top -eq $before
    if ($ok) { $pass++ } elseif ($top -match 'venezia') { & adb -s $Device shell input keyevent KEYCODE_BACK | Out-Null; Start-Sleep -Seconds 1 }
    "{0,-8} {1}  {2}" -f $b, $(if ($ok) { 'CLOSED    ' } else { 'NOT CLOSED' }), $top
}
"$pass of $($Buttons.Count) pages closed"
