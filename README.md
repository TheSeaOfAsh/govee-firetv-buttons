# HDMI Buttons for Fire TV + Govee sync box

Turn the app buttons on your Fire TV remote (Prime Video, Netflix, Disney+, ...) into input buttons for a **Govee HDMI sync box**, such as the AI Sync Box 2 (H6604). Press Netflix and the sync box switches to HDMI 2, with no Govee app and no button on the side of the box.

| Remote button (US 4K Max remote, by default) | Sync box input |
|---|---|
| Prime Video | HDMI 1 |
| Netflix | HDMI 2 |
| Disney+ | HDMI 3 |
| Peacock | HDMI 4 |

Any app button can be assigned to any input with **learn mode**: start learning, press the button, done. Buttons you don't assign keep opening their apps as usual.

> Unofficial project, not affiliated with or endorsed by Amazon or Govee. Use at your own risk; a Fire OS update can break it at any time.

## How it works

1. Pressing an app button makes Fire OS write a line to its system log saying which button opened what. The app reads the log (the `READ_LOGS` permission, granted once over ADB) and recognises the button.
2. It asks Govee's cloud API to switch the sync box input (capability `devices.capabilities.mode`, instance `hdmiSource`).
3. The button also opens its app, or the app's Appstore page when it isn't installed. HDMI Buttons closes that page again, so the Fire TV stays where it was.
4. It runs as an accessibility service, which keeps it running and restarts it after a reboot.

## Requirements

- **A Fire TV running Fire OS 8** (Settings > My Fire TV > About shows the version), e.g. Fire TV Stick 4K Max (2nd gen) or Fire TV Stick 4K (2nd gen). Tested on the Fire TV Stick 4K Max (2nd gen), Fire OS 8.1.8.6.
  Not supported: Fire OS 7 and older devices (Android 9), and Vega OS devices such as the Fire TV Stick 4K Select (they can't run Android apps).
- **A Govee sync box whose API offers HDMI input switching** (`hdmiSource`). Confirmed: AI Sync Box 2 (H6604). The setup tells you if your box doesn't support it.
- **A Govee API key**: Govee Home app > Profile > Settings (gear) > Apply for API Key. It arrives by email.
- **A computer with ADB** ([Android platform-tools](https://developer.android.com/tools/releases/platform-tools)) on the same network as the Fire TV, for the one-time setup. Windows (PowerShell), macOS and Linux are supported.

## Setup

1. **Download** `HDMIButtons-<version>-setup-kit.zip` from [Releases](../../releases) and unzip it.
2. **On the Fire TV**:
   - Turn on Settings > My Fire TV > Developer options > **ADB debugging**. If you don't see Developer options, open Settings > My Fire TV > About and click the device name seven times.
   - Note its IP address: Settings > My Fire TV > About > Network.
3. **Install** (the TV asks once to "Allow USB debugging": choose Always allow, then OK):
   - Windows, in PowerShell inside the unzipped folder:
     ```powershell
     powershell -ExecutionPolicy Bypass -File .\scripts\install.ps1 -Device 192.168.1.50
     ```
   - macOS / Linux:
     ```bash
     ./scripts/hdmibuttons.sh --device 192.168.1.50 install
     ```
   The address is remembered, so later commands don't need it.
4. **Add your Govee API key.** The app finds your sync box on the account by itself:
   ```powershell
   powershell -ExecutionPolicy Bypass -File .\scripts\configure.ps1
   ```
   ```bash
   ./scripts/hdmibuttons.sh configure
   ```
   Use a normal PowerShell window or Windows Terminal; PowerShell ISE can't show the key prompt.
5. **Press a remote app button.** If your remote has the four buttons above, you're done. Otherwise assign your buttons with learn mode, next section.

## Assigning buttons (learn mode)

**On the TV**: open the **HDMI Buttons** app, pick *Learn > HDMI 2*, then press the remote button you want for HDMI 2. *Forget it* puts a button back to opening its app.

**From the computer**:
```powershell
.\scripts\learn.ps1 -Hdmi 2          # then press the button; -Hdmi 0 forgets it
.\scripts\buttons.ps1                # list assignments
.\scripts\buttons.ps1 -Reset         # back to the defaults in the table above
.\scripts\buttons.ps1 -RemoveAll     # every button opens its app again
```
```bash
./scripts/hdmibuttons.sh learn 2
./scripts/hdmibuttons.sh buttons [reset | remove-all | forget MARKER | set MARKER=N]
```

Each button is identified by a marker from the log, such as `tag:r_btn_app_12` (Disney+). Some buttons launch their app directly once it's installed (Netflix does); that shows up as a separate marker (`app:com.netflix.ninja`), so learn the button again after installing the app.

## Everyday use and troubleshooting

- `status.ps1` / `hdmibuttons.sh status` shows the app's state and its recent events: presses, how long each switch took, page closing.
- The HDMI Buttons app on the TV shows the same, plus *Test HDMI 1-4* buttons.
- Nothing happens on a press? Check the status. If log access isn't "active", or the service isn't running, run install again; if that doesn't fix it, reboot the Fire TV. "not assigned" means learn the button.
- The page doesn't close: `configure.ps1 -KeepPageOpen` turns closing off, and `-ClosePage` turns it back on.
- Fire OS updates are the most likely thing to break this. If you rely on it, consider postponing updates.

## Doing it by hand

The scripts only run standard `adb` commands. To set up without them:

```bash
P=io.github.theseaofash.hdmibuttons
adb connect 192.168.1.50:5555
adb install -r HDMIButtons-1.0.0.apk
adb shell pm grant $P android.permission.READ_LOGS
adb shell am force-stop $P        # restart so the grant takes effect (Fire OS pre-starts new apps)
adb shell settings get secure enabled_accessibility_services     # note what's there
adb shell settings put secure enabled_accessibility_services "<existing entries, if any>:$P/.ButtonService"
adb shell settings put secure accessibility_enabled 1
adb shell am broadcast -n $P/.AdbReceiver -a $P.CONFIGURE --es api_key YOUR_KEY
adb shell am broadcast -n $P/.AdbReceiver -a $P.LEARN --ei input 2     # then press a button
adb shell am broadcast -n $P/.AdbReceiver -a $P.STATUS
```

Don't overwrite `enabled_accessibility_services` with only HDMI Buttons if something else is listed there. Custom launchers such as Projectivy use it for their Home-button override.

## Privacy and permissions

- **READ_LOGS** lets the app read the Fire TV's whole system log. It only looks at activity-start lines (`ActivityTaskManager`), and only acts on ones written by the system for a remote button. Nothing from the log is stored or sent anywhere, apart from the app's own short event log on the device.
- **Accessibility service**: it receives only "window changed" events, and only from the Appstore and a few streaming apps, to time closing the page. It can't read screen content (`canRetrieveWindowContent=false`). Its only action is pressing Back.
- **Network**: the app only talks to `openapi.api.govee.com`, to switch inputs and to find your sync box. Your Govee API key is stored in the app's private storage on the Fire TV.
- **ADB commands** (configure, learn, status) are accepted only from the ADB shell. Other apps on the device can't send them.

## Building from source

Windows: `scripts\setup-tools.ps1` installs JDK 17, Gradle 8.11.1 and the Android SDK under `%LOCALAPPDATA%\Android`. Then `scripts\build.ps1` runs the unit tests and builds `app\build\outputs\apk\debug\app-debug.apk`, and `install.ps1` installs it. Elsewhere: JDK 17 + Android SDK (platform 35), then `./gradlew testDebugUnitTest assembleDebug`.

A debug build is signed with a different key from releases. Switching between the two needs an uninstall first, which also clears the app's settings.

To keep updating your own debug builds in place, put a debug keystore at `signing/debug.keystore` (Git ignores it).

Releases: pushing a `v*` tag makes GitHub Actions build a signed APK and a setup kit and attach them to a release. The signing key lives in repository secrets; maintainers create it once with `scripts\new-release-key.ps1`.

## Limitations

- Amazon has blocked button-remapping apps before, by package name. If that happens, building the app under a different `applicationId` is the workaround.
- Tested on one device and remote: Fire TV Stick 4K Max (2nd gen) with the US Alexa Voice Remote Enhanced. Reports from other devices and regions are welcome in Issues; include the output of `status`.
- Only one sync box at a time. With several, pick one with `configure.ps1 -GoveeDevice <ID>`.

## Credits

The idea of detecting app buttons from the system log comes from [FS Controller](https://github.com/cfuentesb30/fs-controller), which remaps these buttons to other apps. HDMI Buttons is an independent implementation.

## License

[MIT](LICENSE)
