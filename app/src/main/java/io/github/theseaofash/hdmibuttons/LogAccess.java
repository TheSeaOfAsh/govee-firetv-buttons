package io.github.theseaofash.hdmibuttons;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;

import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;

/**
 * Whether this process can actually read the system log. READ_LOGS takes effect through the "log"
 * group (gid 1007), which a process only gets if the permission was granted before it started.
 * Fire OS pre-starts newly installed apps, so "granted" alone doesn't mean "working".
 */
final class LogAccess {

    private static final int AID_LOG = 1007;

    private LogAccess() {
    }

    static boolean granted(Context ctx) {
        return ctx.checkSelfPermission(Manifest.permission.READ_LOGS) == PackageManager.PERMISSION_GRANTED;
    }

    static boolean active() {
        try (BufferedReader r = new BufferedReader(new FileReader("/proc/self/status"))) {
            String line;
            while ((line = r.readLine()) != null) {
                if (line.startsWith("Groups:")) {
                    return hasGroup(line.substring("Groups:".length()), AID_LOG);
                }
            }
        } catch (IOException e) {
            return false;
        }
        return false;
    }

    /** True if a whitespace-separated list of group IDs contains {@code gid}. */
    static boolean hasGroup(String groups, int gid) {
        for (String g : groups.trim().split("\\s+")) {
            if (g.equals(Integer.toString(gid))) {
                return true;
            }
        }
        return false;
    }

    static String describe(Context ctx) {
        if (active()) {
            return "active";
        }
        if (granted(ctx)) {
            return "granted but NOT active - the app started before the grant; run install again or reboot";
        }
        return "MISSING - run install (adb shell pm grant " + ctx.getPackageName() + " android.permission.READ_LOGS)";
    }
}
