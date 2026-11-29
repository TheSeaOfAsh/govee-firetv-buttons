# Assigns a remote app button to an input: run it, then press the button on the remote.
#   .\scripts\learn.ps1 -Hdmi 2      # the next app button you press switches to HDMI 2
#   .\scripts\learn.ps1 -Hdmi 0      # the next app button you press goes back to opening its app
param([Parameter(Mandatory = $true)][ValidateRange(0, 4)][int]$Hdmi, [string]$Device, [int]$Timeout = 30)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\env.ps1"
$Device = Resolve-FireTv $Device

Invoke-HdmiCommand $Device 'LEARN' @('--ei', 'input', $Hdmi, '--ei', 'timeout', $Timeout)
Write-Host 'Press the remote app button now...' -ForegroundColor Cyan
$deadline = (Get-Date).AddSeconds($Timeout + 3)
while ((Get-Date) -lt $deadline) {
    Start-Sleep -Milliseconds 800
    $status = Invoke-HdmiCommand $Device 'STATUS'
    if ($status -match '\| (Learned: [^|]+)') { Write-Host $Matches[1] -ForegroundColor Green; exit 0 }
    if ($status -match 'Learning timed out') { Write-Host 'Timed out - no app button was pressed.' -ForegroundColor Yellow; exit 1 }
}
Write-Host 'No answer from the app.' -ForegroundColor Yellow
exit 1
