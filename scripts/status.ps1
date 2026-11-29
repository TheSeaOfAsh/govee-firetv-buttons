# Shows the app's status and its recent events (presses, switch results, page closing).
param([string]$Device, [int]$Lines = 30)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\env.ps1"
$Device = Resolve-FireTv $Device
(Invoke-HdmiCommand $Device 'STATUS') -split ' \| ' | ForEach-Object { $_ }
''
'Recent events:'
Invoke-HdmiCommand $Device 'EVENTS' @('--ei', 'lines', $Lines)
