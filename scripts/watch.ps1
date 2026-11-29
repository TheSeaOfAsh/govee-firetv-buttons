# Live log of what the app sees and does. Ctrl+C to stop.
param([string]$Device)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\env.ps1"
$Device = Resolve-FireTv $Device
& adb -s $Device logcat -v time -s HdmiButtons
