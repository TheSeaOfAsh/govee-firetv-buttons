# Gives the app your Govee API key; the app then finds your sync box on the account by itself.
# The key goes straight to the Fire TV and is never written to disk on this computer.
#   .\scripts\configure.ps1
#   .\scripts\configure.ps1 -GoveeDevice AA:BB:CC:DD:EE:FF:00:11   # if you have more than one sync box
#   .\scripts\configure.ps1 -KeepPageOpen     # don't close the App Store page a button opens (-ClosePage undoes)
# Run it in a normal PowerShell window or Windows Terminal, not in PowerShell ISE.
param([string]$Device, [string]$GoveeDevice, [switch]$KeepPageOpen, [switch]$ClosePage)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\env.ps1"
$Device = Resolve-FireTv $Device

$extras = @()
if ($KeepPageOpen) { $extras += @('--ez', 'dismiss', 'false') }
if ($ClosePage) { $extras += @('--ez', 'dismiss', 'true') }
if ($GoveeDevice) { $extras += @('--es', 'device', $GoveeDevice) }

if (-not $KeepPageOpen -and -not $ClosePage) {
    Write-Host 'Paste your Govee API key at the prompt (right-click pastes) and press Enter. It shows as *** while you type.' -ForegroundColor Cyan
    Write-Host '(No key yet? Govee Home app > Profile > Settings > Apply for API Key; it arrives by email.)' -ForegroundColor DarkGray
    $secure = Read-Host 'Govee API key' -AsSecureString
    $bstr = [Runtime.InteropServices.Marshal]::SecureStringToBSTR($secure)
    try { $key = [Runtime.InteropServices.Marshal]::PtrToStringBSTR($bstr).Trim() }
    finally { [Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr) }
    if (-not $key) { throw 'No API key entered' }
    $extras += @('--es', 'api_key', $key)
}

Invoke-HdmiCommand $Device 'CONFIGURE' $extras
