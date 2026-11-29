# Shows and manages which remote buttons switch which input.
#   .\scripts\buttons.ps1                             # list
#   .\scripts\buttons.ps1 -Reset                      # back to the defaults (US 4K Max remote: Prime 1, Netflix 2, Disney+ 3, Peacock 4)
#   .\scripts\buttons.ps1 -RemoveAll                  # every button goes back to opening its app
#   .\scripts\buttons.ps1 -Forget tag:r_btn_app_12    # one button goes back to opening its app
#   .\scripts\buttons.ps1 -Set tag:r_btn_app_12=1     # assign by marker (markers are listed in brackets)
param([string]$Device, [switch]$Reset, [switch]$RemoveAll, [string]$Forget, [string[]]$Set)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\env.ps1"
$Device = Resolve-FireTv $Device

$extras = @()
if ($RemoveAll) { $extras += @('--ez', 'clear_mappings', 'true') }
if ($Reset) { $extras += @('--ez', 'reset_mappings', 'true') }
if ($Forget) { $extras += @('--es', 'forget', $Forget) }
if ($Set) { $extras += @('--esa', 'map', ($Set -join ',')) }

$reply = if ($extras.Count -gt 0) { Invoke-HdmiCommand $Device 'CONFIGURE' $extras } else { Invoke-HdmiCommand $Device 'STATUS' }
if ($reply -match 'buttons: ([^|]+)') {
    'Assigned buttons:'
    $Matches[1].Trim() -split '; ' | ForEach-Object { "  $_" }
} else {
    $reply
}
