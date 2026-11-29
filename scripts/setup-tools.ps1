# One-time: installs what build.ps1 needs under %LOCALAPPDATA%\Android (about 1 GB on disk).
#   Microsoft OpenJDK 17, Gradle 8.11.1, Android SDK command-line tools 23, platform 35, build-tools 34.
# Every download is checked against its published checksum. Installing the SDK packages means
# accepting the Android SDK terms: https://developer.android.com/studio/terms
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

function Get-Text($url) {
    $c = (Invoke-WebRequest -UseBasicParsing $url).Content
    if ($c -is [byte[]]) { [Text.Encoding]::ASCII.GetString($c) } else { $c }
}
function Get-Verified($url, $file, $algorithm, $expected) {
    if (-not (Test-Path $file)) { Invoke-WebRequest -UseBasicParsing $url -OutFile $file }
    if ((Get-FileHash $file -Algorithm $algorithm).Hash -ne $expected.ToUpper()) {
        Remove-Item $file -Force
        throw "Checksum mismatch for $url"
    }
}

$root = Join-Path $env:LOCALAPPDATA 'Android'
$dl = Join-Path $env:TEMP 'hdmibuttons-tools'
New-Item -ItemType Directory -Force $root, $dl | Out-Null

if (-not (Get-ChildItem $root -Directory -Filter 'jdk-17*' -ErrorAction SilentlyContinue)) {
    "Downloading JDK 17..."
    $u = 'https://aka.ms/download-jdk/microsoft-jdk-17-windows-x64.zip'
    $sha = ((Get-Text "$u.sha256sum.txt").Trim() -split '\s+')[0]
    Get-Verified $u (Join-Path $dl 'jdk17.zip') SHA256 $sha
    Expand-Archive (Join-Path $dl 'jdk17.zip') -DestinationPath $root -Force
}
$jdk = Get-ChildItem $root -Directory -Filter 'jdk-17*' | Sort-Object Name -Descending | Select-Object -First 1
$env:JAVA_HOME = $jdk.FullName
$env:Path = "$($jdk.FullName)\bin;$env:Path"
"JDK: $($jdk.FullName)"

if (-not (Test-Path (Join-Path $root 'gradle-8.11.1'))) {
    "Downloading Gradle 8.11.1..."
    $u = 'https://services.gradle.org/distributions/gradle-8.11.1-bin.zip'
    Get-Verified $u (Join-Path $dl 'gradle.zip') SHA256 (Get-Text "$u.sha256").Trim()
    Expand-Archive (Join-Path $dl 'gradle.zip') -DestinationPath $root -Force
}
"Gradle: $(Join-Path $root 'gradle-8.11.1')"

$sdk = Join-Path $root 'Sdk'
$cli = Join-Path $sdk 'cmdline-tools\latest\bin\android.exe'
if (-not (Test-Path $cli)) {
    "Downloading Android command-line tools..."
    $u = 'https://dl.google.com/android/repository/commandlinetools-win-16111833_latest.zip'
    Get-Verified $u (Join-Path $dl 'cmdline-tools.zip') SHA1 '57d04f2d75eb8e8fffc5000a987e5de4b5a63e9d'
    $x = Join-Path $dl 'cmdline-tools'
    if (Test-Path $x) { Remove-Item $x -Recurse -Force }
    Expand-Archive (Join-Path $dl 'cmdline-tools.zip') -DestinationPath $x -Force
    New-Item -ItemType Directory -Force (Join-Path $sdk 'cmdline-tools') | Out-Null
    Move-Item (Join-Path $x 'cmdline-tools') (Join-Path $sdk 'cmdline-tools\latest')
}

"Installing SDK platform 35 and build-tools 34..."
& $cli --sdk="$sdk" sdk install 'platforms/android-35' 'build-tools/34.0.0' | Select-Object -Last 2
if ($LASTEXITCODE -ne 0) { throw "SDK package install failed" }
& $cli --sdk="$sdk" sdk list

Remove-Item $dl -Recurse -Force
"Done. Build with scripts\build.ps1"
