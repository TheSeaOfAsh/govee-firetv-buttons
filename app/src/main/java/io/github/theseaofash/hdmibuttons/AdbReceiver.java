package io.github.theseaofash.hdmibuttons;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

/**
 * Commands from the adb shell. The manifest requires senders to hold DUMP, which the adb shell has
 * and normal apps can't get. Results come back as the broadcast's result data.
 *
 * <pre>
 * P=io.github.theseaofash.hdmibuttons
 * adb shell am broadcast -n $P/.AdbReceiver -a $P.CONFIGURE --es api_key KEY      # finds the sync box itself
 *     [--es device AA:BB:..] [--ez dismiss false] [--esa map tag:r_btn_app_1=2,lib:deeplink_prime_video=1]
 *     [--es forget tag:r_btn_app_1] [--ez reset_mappings true] [--ez clear_mappings true] [--ez clear true]
 * adb shell am broadcast -n $P/.AdbReceiver -a $P.LEARN --ei input 2 [--ei timeout 30]   # next button press -> HDMI 2
 * adb shell am broadcast -n $P/.AdbReceiver -a $P.STATUS
 * adb shell am broadcast -n $P/.AdbReceiver -a $P.EVENTS [--ei lines 40]
 * adb shell am broadcast -n $P/.AdbReceiver -a $P.SIMULATE --es button peacock   # or --es marker tag:...; [--ez switch true]
 * </pre>
 */
public class AdbReceiver extends BroadcastReceiver {

    private static final String P = "io.github.theseaofash.hdmibuttons.";

    @Override
    public void onReceive(Context ctx, Intent intent) {
        EventLog.init(ctx);
        String action = intent.getAction() == null ? "" : intent.getAction();
        switch (action) {
            case P + "CONFIGURE":
                configure(ctx, intent);
                break;
            case P + "LEARN":
                reply(learn(intent));
                break;
            case P + "SIMULATE":
                reply(simulate(intent));
                break;
            case P + "EVENTS":
                reply(EventLog.tail(intent.getIntExtra("lines", 40)));
                break;
            case P + "STATUS":
                reply(status(ctx));
                break;
            default:
                reply("unknown action " + action);
        }
    }

    private void configure(Context ctx, Intent intent) {
        SharedPreferences.Editor e = Config.prefs(ctx).edit();
        if (intent.getBooleanExtra("clear", false)) {
            e.clear();
        }
        String key = trimmed(intent.getStringExtra(Config.KEY_API));
        String device = trimmed(intent.getStringExtra(Config.KEY_DEVICE));
        if (key != null) {
            e.putString(Config.KEY_API, key);
        }
        if (intent.hasExtra(Config.KEY_DISMISS)) {
            e.putBoolean(Config.KEY_DISMISS, intent.getBooleanExtra(Config.KEY_DISMISS, true));
        }
        e.commit();

        if (intent.getBooleanExtra("clear_mappings", false)) {
            Config.clearMappings(ctx);
        }
        if (intent.getBooleanExtra("reset_mappings", false)) {
            Config.resetMappings(ctx);
        }
        String[] maps = intent.getStringArrayExtra("map");
        if (maps == null && intent.getStringExtra("map") != null) {
            maps = intent.getStringExtra("map").split(",");
        }
        StringBuilder notes = new StringBuilder();
        if (maps != null) {
            for (String m : maps) {
                int eq = m.lastIndexOf('=');
                try {
                    Config.setMapping(ctx, m.substring(0, eq).trim(), Integer.parseInt(m.substring(eq + 1).trim()), null);
                } catch (RuntimeException ex) {
                    notes.append(" | bad map entry '").append(m).append("' (use marker=input)");
                }
            }
        }
        String forget = trimmed(intent.getStringExtra("forget"));
        if (forget != null) {
            Config.setMapping(ctx, forget, 0, null);
        }

        Config c = Config.load(ctx);
        if (key != null || device != null) {
            // Look the sync box up on the account (network, so off the main thread).
            final PendingResult pending = goAsync();
            final String apiKey = key != null ? key : c.apiKey;
            new Thread(() -> {
                String found = apiKey.isEmpty() ? "No API key set" : GoveeSetup.discover(ctx, apiKey, device);
                String summary = found + " | " + summary(Config.load(ctx)) + notes;
                EventLog.add("config updated: " + summary);
                pending.setResultData(ascii(summary));
                pending.finish();
            }, "govee-setup").start();
            return;
        }
        String summary = summary(c) + notes;
        EventLog.add("config updated: " + summary);
        reply(summary);
    }

    private static String learn(Intent intent) {
        ButtonService s = ButtonService.instance;
        if (s == null) {
            return "service not running";
        }
        int input = intent.getIntExtra("input", -1);
        if (input < 0 || input > 4) {
            return "give --ei input 1-4 (or 0 to forget the button)";
        }
        int timeout = Math.max(5, Math.min(120, intent.getIntExtra("timeout", 30)));
        s.startLearning(input, timeout * 1000L);
        return "learning: press a remote app button within " + timeout + " s (-> " + Config.inputName(input) + ")";
    }

    private static String simulate(Intent intent) {
        ButtonService s = ButtonService.instance;
        if (s == null) {
            return "service not running";
        }
        String marker = trimmed(intent.getStringExtra("marker"));
        if (marker == null) {
            String b = intent.getStringExtra("button");
            if ("prime".equals(b)) {
                marker = "lib:deeplink_prime_video";
            } else if ("netflix".equals(b)) {
                marker = "tag:r_btn_app_1";
            } else if ("disney".equals(b)) {
                marker = "tag:r_btn_app_12";
            } else if ("peacock".equals(b)) {
                marker = "tag:r_btn_app_77";
            }
        }
        if (marker == null) {
            return "give --es marker <marker> or --es button prime|netflix|disney|peacock";
        }
        s.handlePress(marker, intent.getBooleanExtra("switch", false));
        return "simulated " + marker;
    }

    private static String status(Context ctx) {
        Config c = Config.load(ctx);
        String learn = ButtonService.learnStatus;
        return "service=" + (ButtonService.running ? "running" : "not running")
                + " | log access=" + LogAccess.describe(ctx)
                + " | " + summary(c)
                + (learn.isEmpty() ? "" : " | " + learn)
                + " | last button: " + ButtonService.lastButton
                + " | last result: " + ButtonService.lastResult;
    }

    static String summary(Config c) {
        return "sync box=" + c.deviceSummary() + " key=" + c.maskedKey()
                + " | buttons: " + c.mappingSummary("; ") + " | close page=" + c.dismiss;
    }

    private void reply(String data) {
        if (isOrderedBroadcast()) {
            setResultData(ascii(data));
        }
    }

    /** Plain ASCII for terminals that don't show UTF-8 (Windows PowerShell 5.1 shows the arrow as garbage). */
    private static String ascii(String s) {
        return s.replace("→", "->");
    }

    private static String trimmed(String s) {
        if (s == null) {
            return null;
        }
        String t = s.trim();
        return t.isEmpty() ? null : t;
    }
}
