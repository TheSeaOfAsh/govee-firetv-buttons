# HDMI Buttons for Fire TV + Govee sync box

Turn the app buttons on your Fire TV remote (Prime Video, Netflix, Disney+ and so on) into input buttons for a **Govee HDMI sync box**, such as the AI Sync Box 2 (H6604). Press Netflix, and the sync box switches to HDMI 2. No Govee app, no reaching for the button on the side of the box.

Out of the box, the four buttons on the US Fire TV Stick 4K Max remote are assigned like this:

| Remote button | Sync box input |
|---|---|
| Prime Video | HDMI 1 |
| Netflix | HDMI 2 |
| Disney+ | HDMI 3 |
| Peacock | HDMI 4 |

With **learn mode** you can assign any app button on any remote to any input: start learning, press the button, done. Buttons you don't assign keep opening their apps as usual.

> [!NOTE]
> Unofficial project, not affiliated with or endorsed by Amazon or Govee. Use at your own risk: a Fire OS update can break it at any time.

## Contents

- [How it works](#how-it-works)
- [Requirements](#requirements)
- [Setup](#setup)
- [Assigning buttons (learn mode)](#assigning-buttons-learn-mode)
- [Command reference](#command-reference)
- [Troubleshooting](#troubleshooting)
- [Setting up without the scripts](#setting-up-without-the-scripts)
- [Privacy and permissions](#privacy-and-permissions)
- [Building from source](#building-from-source)
- [Limitations](#limitations)

## How it works

1. Pressing an app button makes Fire OS write a line to its system log saying which button opened what. HDMI Buttons reads the log and recognises the button. This needs the `READ_LOGS` permission, which you grant once over ADB.
2. It asks Govee's cloud API to switch the sync box's input.
3. The button also opens its app, or the app's Appstore page if it isn't installed. HDMI Buttons closes that page again, so the Fire TV stays on whatever you were doing.
4. It runs as an accessibility service, which keeps it running in the background and restarts it after a reboot.

A switch takes about 1–4 seconds, almost all of it waiting on Govee's cloud.

## Requirements

| You need | Details |
|---|---|
| **A Fire TV on Fire OS 8** | Check under Settings > My Fire TV > About. See the compatibility table below. |
| **A Govee sync box that supports input switching through Govee's API** | Confirmed: AI Sync Box 2 (H6604). Setup tells you if your box isn't supported. |
| **A Govee API key** | Govee Home app > Profile > Settings (gear icon) > Apply for API Key. It arrives by email. |
| **A computer on the same network as the Fire TV** | Windows, macOS or Linux, with [ADB (Android platform-tools)](https://developer.android.com/tools/releases/platform-tools) installed and on your PATH. Only needed for the one-time setup. |

**Fire TV compatibility**

| Device | Status |
|---|---|
| Fire TV Stick 4K Max (2nd gen), Fire OS 8.1.8.6 | Tested |
| Other Fire OS 8 devices, e.g. Fire TV Stick 4K (2nd gen) | Should work, not yet tested |
| Fire OS 7 and older (Android 9 based) | Not supported |
| Vega OS devices, e.g. Fire TV Stick 4K Select | Not supported: they can't run Android apps |

## Setup

### 1. Download

Download `HDMIButtons-<version>-setup-kit.zip` from [Releases](../../releases) and unzip it.

### 2. Prepare the Fire TV

1. Turn on **Settings > My Fire TV > Developer options > ADB debugging**.
   If there's no Developer options menu, go to Settings > My Fire TV > About and select the device name seven times.
2. Write down the Fire TV's **IP address**, from Settings > My Fire TV > About > Network (for example `192.168.0.23`).

### 3. Install

In the commands below, replace `<fire-tv-ip>` with the address from step 2. You only need it the first time; the scripts remember it.

The first time, the TV asks **"Allow USB debugging?"**: tick *Always allow from this computer*, then choose OK.

**Windows:** open PowerShell in the unzipped folder (in File Explorer, type `powershell` in the address bar and press Enter). Allow the scripts for this window, then install:

```powershell
Set-ExecutionPolicy -Scope Process Bypass -Force
.\scripts\install.ps1 -Device <fire-tv-ip>
```

**macOS / Linux:** open a terminal in the unzipped folder:

```bash
./scripts/hdmibuttons.sh --device <fire-tv-ip> install
```

### 4. Add your Govee API key

The app then finds your sync box on your Govee account by itself.

```powershell
.\scripts\configure.ps1
```

```bash
./scripts/hdmibuttons.sh configure
```

Paste the key when asked; it stays hidden while you type. On Windows, use a regular PowerShell window or Windows Terminal: PowerShell ISE can't show the prompt.

### 5. Try it

Press an app button on the remote. If your remote has the four buttons in the table at the top, you're done. Otherwise, assign your buttons with learn mode.

## Assigning buttons (learn mode)

**On the TV:** open the **HDMI Buttons** app, select *Learn > HDMI 2*, then press the remote button you want for HDMI 2. *Forget it* puts a button back to opening its app.

**From the computer:**

```powershell
.\scripts\learn.ps1 -Hdmi 2      # then press the button within 30 seconds
.\scripts\learn.ps1 -Hdmi 0      # the next button you press goes back to opening its app
```

```bash
./scripts/hdmibuttons.sh learn 2
./scripts/hdmibuttons.sh learn 0
```

Each button is identified by a *marker* from the log, for example `tag:r_btn_app_12` for Disney+. Some buttons launch their app directly once it's installed (Netflix does), which shows up as a different marker (`app:com.netflix.ninja`). If a button stops switching after you install its app, learn it again.

## Command reference

Windows commands assume you've run `Set-ExecutionPolicy -Scope Process Bypass -Force` in the current window (see [Install](#3-install)).

| Task | Windows (PowerShell) | macOS / Linux |
|---|---|---|
| Install or update the app | `.\scripts\install.ps1 [-Device <ip>] [-Apk <file>]` | `./scripts/hdmibuttons.sh [--device <ip>] install [file]` |
| Set the Govee API key | `.\scripts\configure.ps1` | `./scripts/hdmibuttons.sh configure` |
| Assign the next button pressed | `.\scripts\learn.ps1 -Hdmi <1-4, or 0>` | `./scripts/hdmibuttons.sh learn <1-4, or 0>` |
| List assigned buttons | `.\scripts\buttons.ps1` | `./scripts/hdmibuttons.sh buttons` |
| Restore the default buttons | `.\scripts\buttons.ps1 -Reset` | `./scripts/hdmibuttons.sh buttons reset` |
| Unassign every button | `.\scripts\buttons.ps1 -RemoveAll` | `./scripts/hdmibuttons.sh buttons remove-all` |
| Show status and recent events | `.\scripts\status.ps1` | `./scripts/hdmibuttons.sh status` |
| Follow the live log | `.\scripts\watch.ps1` | `adb logcat -s HdmiButtons` |
| Uninstall | `.\scripts\uninstall.ps1` | `./scripts/hdmibuttons.sh uninstall` |

To update to a new release, download its setup kit and run install again. Your settings are kept.

## Troubleshooting

Start with `status` (or open the HDMI Buttons app on the TV, which also has *Test HDMI 1–4* buttons). It shows whether everything is set up, plus recent presses, switch times and page closing.

| Symptom | Fix |
|---|---|
| Status says log access isn't **active** | Run install again. If it still isn't active, restart the Fire TV (Settings > My Fire TV > Restart). |
| Status says the service is **not running** | Run install again, then restart the Fire TV. |
| A press shows **"not assigned - left alone"** | That button isn't assigned yet; use learn mode. |
| The Appstore page stays open after a press | Update to the latest HDMI Buttons release. To stop closing pages entirely: `.\scripts\configure.ps1 -KeepPageOpen` (`-ClosePage` turns it back on). |
| **"Can't reach … over ADB"** | Check ADB debugging is on and the IP address is right. Accept the "Allow USB debugging?" prompt on the TV. |
| Setup says no device supports input switching | Your Govee box doesn't support it through Govee's API. |
| More than one sync box on your account | Pick one: `.\scripts\configure.ps1 -GoveeDevice <device ID>` (setup lists the IDs). |

Fire OS updates are the most likely thing to break this. If you rely on it, consider postponing updates.

## Setting up without the scripts

The scripts only run standard `adb` commands. To do it by hand, replace the `<...>` placeholders:

```bash
P=io.github.theseaofash.hdmibuttons
adb connect <fire-tv-ip>:5555
adb install -r HDMIButtons-<version>.apk
adb shell pm grant $P android.permission.READ_LOGS
adb shell am force-stop $P       # restart so the grant takes effect (Fire OS pre-starts new apps)
adb shell settings get secure enabled_accessibility_services      # note what's already there
adb shell settings put secure enabled_accessibility_services "<existing entries>:$P/.ButtonService"
adb shell settings put secure accessibility_enabled 1
adb shell am broadcast -n $P/.AdbReceiver -a $P.CONFIGURE --es api_key <your-govee-api-key>
adb shell am broadcast -n $P/.AdbReceiver -a $P.LEARN --ei input 2      # then press a button
adb shell am broadcast -n $P/.AdbReceiver -a $P.STATUS
```

> [!WARNING]
> If `enabled_accessibility_services` already lists something, keep it and add HDMI Buttons after a colon. Custom launchers such as Projectivy rely on that setting for their Home-button override. If nothing was listed, use just `$P/.ButtonService`.

## Privacy and permissions

| What | Why, and what it can do |
|---|---|
| **READ_LOGS** | Lets the app read the Fire TV's system log. It only looks at activity-start lines (`ActivityTaskManager`), and only acts on ones the system writes for a remote button press. Nothing from the log is stored or sent anywhere, apart from the app's own short event log on the device. |
| **Accessibility service** | Receives only "window changed" events, and only from the Appstore and a few streaming apps, to time closing the page. It can't read screen content (`canRetrieveWindowContent=false`). Its only action is pressing Back. |
| **Internet** | Only to `openapi.api.govee.com`, to switch inputs and find your sync box. Your Govee API key is stored in the app's private storage on the Fire TV. |
| **ADB commands** | Configure, learn and status are accepted only from the ADB shell. Other apps on the Fire TV can't send them. |

## Building from source

**Windows**

```powershell
.\scripts\setup-tools.ps1      # once: JDK 17, Gradle 8.11.1 and the Android SDK under %LOCALAPPDATA%\Android
.\scripts\build.ps1            # unit tests + app\build\outputs\apk\debug\app-debug.apk  (-Clean for a full rebuild)
.\scripts\install.ps1          # installs the build
```

**macOS / Linux:** install JDK 17 and the Android SDK (platform 35), then run `./gradlew testDebugUnitTest assembleDebug`.

Debug builds are signed with a different key from releases. Switching between a debug build and a release needs an uninstall first, which also clears the app's settings. To keep updating your own debug builds in place, keep a debug keystore at `signing/debug.keystore` (Git ignores it).

**Releases (maintainers):** pushing a `v*` tag makes GitHub Actions build a signed APK and a setup kit and attach them to a release. The signing key lives in repository secrets; create it once with `.\scripts\new-release-key.ps1 -Repo <owner>/<repo>`.

## Limitations

- Amazon has blocked button-remapping apps before, by package name. If that happens, building the app under a different `applicationId` is the workaround.
- So far tested on one device and remote: Fire TV Stick 4K Max (2nd gen) with the US Alexa Voice Remote Enhanced. Reports from other devices and regions are welcome in [Issues](../../issues); please include the output of `status`.
- One sync box at a time.

## Credits

The idea of detecting app buttons from the system log comes from [FS Controller](https://github.com/cfuentesb30/fs-controller), which remaps these buttons to open other apps. HDMI Buttons is an independent implementation.

## License

[MIT](LICENSE)
