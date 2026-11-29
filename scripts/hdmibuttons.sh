#!/usr/bin/env bash
# HDMI Buttons setup for macOS / Linux (also works in Git Bash on Windows). Needs adb on PATH.
#
#   ./scripts/hdmibuttons.sh --device 192.168.1.50 install [path/to.apk]   # first time; the address is remembered
#   ./scripts/hdmibuttons.sh configure [--govee-device AA:BB:..]            # asks for your Govee API key
#   ./scripts/hdmibuttons.sh learn 2          # the next remote app button you press switches to HDMI 2 (0 = forget it)
#   ./scripts/hdmibuttons.sh buttons [reset | remove-all | forget MARKER | set MARKER=N]
#   ./scripts/hdmibuttons.sh status           # status and recent events
#   ./scripts/hdmibuttons.sh uninstall
set -euo pipefail

PKG=io.github.theseaofash.hdmibuttons
SVC="$PKG/.ButtonService"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
DEVICE_FILE="$ROOT/.firetv-device"
DEVICE="${FIRETV_DEVICE:-}"

die() { echo "error: $*" >&2; exit 1; }

if [ "${1:-}" = "--device" ]; then
    [ $# -ge 2 ] || die "--device needs the Fire TV's IP address"
    DEVICE="$2"
    shift 2
fi
COMMAND="${1:-help}"
[ $# -gt 0 ] && shift

resolve_device() {
    command -v adb >/dev/null 2>&1 || die "adb not found - install Android platform-tools and put it on PATH"
    if [ -z "$DEVICE" ] && [ -f "$DEVICE_FILE" ]; then
        DEVICE="$(tr -d '[:space:]' < "$DEVICE_FILE")"
    fi
    [ -n "$DEVICE" ] || die "which Fire TV? run once with --device <its IP> (Settings > My Fire TV > About > Network)"
    case "$DEVICE" in *:*) ;; *) DEVICE="$DEVICE:5555" ;; esac
    adb connect "$DEVICE" >/dev/null 2>&1 || true
    local state
    state="$(adb -s "$DEVICE" get-state 2>/dev/null | tr -d '\r' || true)"
    [ "$state" = "device" ] || die "can't reach $DEVICE over ADB - turn on Developer options > ADB debugging and accept the prompt on the TV"
    echo "$DEVICE" > "$DEVICE_FILE"
}

# Sends a command to the app (see AdbReceiver.java) and prints its reply.
app() {
    local action="$1"
    shift
    local out
    out="$(adb -s "$DEVICE" shell am broadcast -f 0x20 -n "$PKG/.AdbReceiver" -a "$PKG.$action" "$@" | tr -d '\r')"
    if [[ "$out" == *'data="'* ]]; then
        out="${out#*data=\"}"
        printf '%s\n' "${out%\"}"
    else
        echo "(no reply - is the app installed? run: $0 install)"
    fi
}

accessibility_list() {
    adb -s "$DEVICE" shell settings get secure enabled_accessibility_services | tr -d '\r'
}

case "$COMMAND" in
    install)
        resolve_device
        APK="${1:-}"
        if [ -z "$APK" ]; then
            APK="$(ls -t "$ROOT"/*.apk 2>/dev/null | head -n 1 || true)"
            [ -n "$APK" ] || APK="$ROOT/app/build/outputs/apk/debug/app-debug.apk"
        fi
        [ -f "$APK" ] || die "no APK found - download HDMIButtons-*.apk from the releases page, or pass its path"
        echo "Installing $APK on $DEVICE"
        adb -s "$DEVICE" install -r "$APK"
        echo "Granting log access (READ_LOGS)"
        adb -s "$DEVICE" shell pm grant "$PKG" android.permission.READ_LOGS
        current="$(accessibility_list)"
        if [[ ":$current:" == *":$SVC:"* ]]; then
            new="$current"
        else
            # Fire OS pre-starts new installs, possibly before the grant; restart the app so it gets log
            # access. Only safe while the service isn't enabled (force-stop would disable it).
            adb -s "$DEVICE" shell am force-stop "$PKG"
            if [ -z "$current" ] || [ "$current" = "null" ]; then new="$SVC"; else new="$current:$SVC"; fi
        fi
        echo "Enabling the background service"
        adb -s "$DEVICE" shell settings put secure enabled_accessibility_services "$new"
        adb -s "$DEVICE" shell settings put secure accessibility_enabled 1
        adb -s "$DEVICE" shell dumpsys deviceidle whitelist "+$PKG" >/dev/null
        sleep 2
        status="$(app STATUS)"
        echo "$status" | sed 's/ | /\n/g' | head -n 3
        if [[ "$status" == *"log access=active"* ]]; then
            echo "Next: $0 configure"
        else
            echo "Log access is not active yet, so presses won't be seen. Reboot the Fire TV and check: $0 status" >&2
        fi
        ;;
    configure)
        resolve_device
        extras=()
        if [ "${1:-}" = "--govee-device" ]; then
            [ $# -ge 2 ] || die "--govee-device needs the device ID"
            extras+=(--es device "$2")
        fi
        echo "Paste your Govee API key and press Enter (input is hidden)."
        echo "(No key yet? Govee Home app > Profile > Settings > Apply for API Key.)"
        read -r -s -p "Govee API key: " KEY
        echo
        [ -n "$KEY" ] || die "no API key entered"
        app CONFIGURE --es api_key "$KEY" "${extras[@]+"${extras[@]}"}"
        ;;
    learn)
        resolve_device
        INPUT="${1:-}"
        [[ "$INPUT" =~ ^[0-4]$ ]] || die "usage: $0 learn <1-4, or 0 to forget the button>"
        app LEARN --ei input "$INPUT" --ei timeout 30
        echo "Press the remote app button now..."
        for _ in $(seq 1 40); do
            sleep 0.8
            status="$(app STATUS)"
            if [[ "$status" == *"Learned: "* ]]; then
                echo "$status" | grep -o 'Learned: [^|]*'
                exit 0
            fi
            if [[ "$status" == *"Learning timed out"* ]]; then
                die "timed out - no app button was pressed"
            fi
        done
        die "no answer from the app"
        ;;
    buttons)
        resolve_device
        case "${1:-}" in
            "") reply="$(app STATUS)" ;;
            reset) reply="$(app CONFIGURE --ez reset_mappings true)" ;;
            remove-all) reply="$(app CONFIGURE --ez clear_mappings true)" ;;
            forget) [ $# -ge 2 ] || die "usage: $0 buttons forget MARKER"; reply="$(app CONFIGURE --es forget "$2")" ;;
            set) [ $# -ge 2 ] || die "usage: $0 buttons set MARKER=N"; reply="$(app CONFIGURE --es map "$2")" ;;
            *) die "usage: $0 buttons [reset | remove-all | forget MARKER | set MARKER=N]" ;;
        esac
        echo "Assigned buttons:"
        echo "$reply" | sed -n 's/.*buttons: \([^|]*\).*/\1/p' | sed 's/; /\n/g' | sed 's/^/  /'
        ;;
    status)
        resolve_device
        app STATUS | sed 's/ | /\n/g'
        echo
        echo "Recent events:"
        app EVENTS --ei lines 30
        ;;
    uninstall)
        resolve_device
        current="$(accessibility_list)"
        new=""
        IFS=':' read -r -a parts <<< "${current/null/}"
        for p in "${parts[@]+"${parts[@]}"}"; do
            [ -n "$p" ] && [ "$p" != "$SVC" ] && new="${new:+$new:}$p"
        done
        if [ -n "$new" ]; then
            adb -s "$DEVICE" shell settings put secure enabled_accessibility_services "$new"
        else
            adb -s "$DEVICE" shell settings delete secure enabled_accessibility_services >/dev/null
            adb -s "$DEVICE" shell settings put secure accessibility_enabled 0
        fi
        adb -s "$DEVICE" shell dumpsys deviceidle whitelist "-$PKG" >/dev/null || true
        adb -s "$DEVICE" uninstall "$PKG"
        echo "Accessibility services now: $(accessibility_list)"
        ;;
    help|-h|--help)
        sed -n '2,9p' "$0" | sed 's/^# \{0,1\}//'
        ;;
    *)
        die "unknown command '$COMMAND' (try: $0 help)"
        ;;
esac
