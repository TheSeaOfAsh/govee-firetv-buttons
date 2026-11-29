# Maintainers only, once: creates the key that signs release APKs and stores it as GitHub Actions secrets.
# Every release must be signed with this same key, or users can't update. Back up the output folder
# (e.g. in a password manager) - if the key is lost, users would have to uninstall and set up again.
#
#   .\scripts\new-release-key.ps1 -Repo TheSeaOfAsh/govee-firetv-buttons
# Needs: the JDK from setup-tools.ps1, and the GitHub CLI signed in (gh auth login).
param(
    [Parameter(Mandatory = $true)][string]$Repo,
    [string]$OutDir = (Join-Path ([Environment]::GetFolderPath('MyDocuments')) 'hdmibuttons-release-key')
)
$ErrorActionPreference = 'Stop'
. "$PSScriptRoot\env.ps1"
if (-not $jdk) { throw 'JDK not found - run scripts\setup-tools.ps1 first' }
if (-not (Get-Command gh -ErrorAction SilentlyContinue)) { throw 'GitHub CLI (gh) not found' }
& gh auth status | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'Sign in first: gh auth login' }

$keystore = Join-Path $OutDir 'release.jks'
if (Test-Path $keystore) { throw "$keystore already exists - reuse it instead of making a new key" }
New-Item -ItemType Directory -Force $OutDir | Out-Null

$alias = 'hdmibuttons'
$bytes = New-Object byte[] 24
[Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($bytes)
$password = [Convert]::ToBase64String($bytes).Replace('+', 'A').Replace('/', 'B').TrimEnd('=')

& keytool -genkeypair -keystore $keystore -storetype PKCS12 -alias $alias -keyalg RSA -keysize 4096 `
    -validity 10950 -storepass $password -keypass $password -dname 'CN=HDMI Buttons, O=TheSeaOfAsh' | Out-Null
if ($LASTEXITCODE -ne 0) { throw 'keytool failed' }

@"
HDMI Buttons release signing key - KEEP THIS SAFE AND BACKED UP
Keystore: $keystore
Alias:    $alias
Password: $password   (store and key password are the same)
GitHub secrets set on $Repo on $(Get-Date -Format yyyy-MM-dd):
  RELEASE_KEYSTORE_BASE64, RELEASE_KEYSTORE_PASSWORD, RELEASE_KEY_ALIAS
"@ | Set-Content (Join-Path $OutDir 'README-release-key.txt') -Encoding utf8

foreach ($s in @(
        @{ Name = 'RELEASE_KEYSTORE_BASE64'; Value = [Convert]::ToBase64String([IO.File]::ReadAllBytes($keystore)) },
        @{ Name = 'RELEASE_KEYSTORE_PASSWORD'; Value = $password },
        @{ Name = 'RELEASE_KEY_ALIAS'; Value = $alias })) {
    & gh secret set $s.Name --repo $Repo --body $s.Value
    if ($LASTEXITCODE -ne 0) { throw "Setting GitHub secret $($s.Name) failed" }
}

"Release key created in $OutDir and stored as secrets on $Repo."
"Back up that folder now. Then publish a release by pushing a tag, e.g.:  git tag v1.0.0; git push origin v1.0.0"
