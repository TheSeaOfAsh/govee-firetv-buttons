package io.github.theseaofash.hdmibuttons;

import android.content.Context;
import android.content.SharedPreferences;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/** Settings stored on the Fire TV. Changed over ADB ({@link AdbReceiver}) or from the on-TV status page. */
final class Config {

    static final String PREFS = "config";
    static final String KEY_API = "api_key";
    static final String KEY_DEVICE = "device";
    static final String KEY_DEVICE_NAME = "device_name";
    static final String KEY_SKU = "sku";
    static final String KEY_DISMISS = "dismiss";
    private static final String KEY_MAPPINGS_INIT = "mappings_init";
    private static final String MAP = "map:";
    private static final String LABEL = "label:";

    /** One remote button → input assignment. */
    static final class Mapping {
        final String marker;
        final String label;
        final int input;

        Mapping(String marker, String label, int input) {
            this.marker = marker;
            this.label = label;
            this.input = input;
        }
    }

    final String apiKey;
    final String device;
    final String deviceName;
    final String sku;
    final boolean dismiss;
    final List<Mapping> mappings = new ArrayList<>();

    private Config(SharedPreferences p) {
        apiKey = p.getString(KEY_API, "");
        device = p.getString(KEY_DEVICE, "");
        deviceName = p.getString(KEY_DEVICE_NAME, "");
        sku = p.getString(KEY_SKU, "");
        dismiss = p.getBoolean(KEY_DISMISS, true);
        for (Map.Entry<String, ?> e : p.getAll().entrySet()) {
            if (e.getKey().startsWith(MAP) && e.getValue() instanceof Integer) {
                String marker = e.getKey().substring(MAP.length());
                String label = p.getString(LABEL + marker, ButtonRules.describe(marker));
                mappings.add(new Mapping(marker, label, (Integer) e.getValue()));
            }
        }
        mappings.sort((a, b) -> a.input != b.input ? Integer.compare(a.input, b.input) : a.label.compareTo(b.label));
    }

    static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    static Config load(Context ctx) {
        SharedPreferences p = prefs(ctx);
        if (!p.getBoolean(KEY_MAPPINGS_INIT, false)) {
            resetMappings(ctx);
        }
        return new Config(p);
    }

    /** HDMI input 1-4 for this button, or -1 if the button isn't assigned (it then keeps its normal behaviour). */
    int inputFor(String marker) {
        for (Mapping m : mappings) {
            if (m.marker.equals(marker)) {
                return m.input;
            }
        }
        return -1;
    }

    String labelFor(String marker) {
        for (Mapping m : mappings) {
            if (m.marker.equals(marker)) {
                return m.label;
            }
        }
        return ButtonRules.describe(marker);
    }

    boolean isComplete() {
        return !apiKey.isEmpty() && !device.isEmpty() && !sku.isEmpty();
    }

    String maskedKey() {
        if (apiKey.isEmpty()) {
            return "(not set)";
        }
        return apiKey.length() <= 4 ? "****" : "****" + apiKey.substring(apiKey.length() - 4);
    }

    String deviceSummary() {
        if (device.isEmpty()) {
            return "(not set)";
        }
        return sku + (deviceName.isEmpty() ? "" : " '" + deviceName + "'") + " " + device;
    }

    String mappingSummary(String separator) {
        if (mappings.isEmpty()) {
            return "(no buttons assigned - learn some)";
        }
        StringBuilder b = new StringBuilder();
        for (Mapping m : mappings) {
            if (b.length() > 0) {
                b.append(separator);
            }
            b.append(m.label).append(" → HDMI ").append(m.input).append("  [").append(m.marker).append(']');
        }
        return b.toString();
    }

    /** Assigns a button to input 1-4; input 0 (or less) removes the assignment. */
    static void setMapping(Context ctx, String marker, int input, String label) {
        SharedPreferences.Editor e = prefs(ctx).edit();
        if (input >= 1 && input <= 4) {
            e.putInt(MAP + marker, input);
            e.putString(LABEL + marker, label == null || label.isEmpty() ? ButtonRules.describe(marker) : label);
        } else {
            e.remove(MAP + marker).remove(LABEL + marker);
        }
        e.putBoolean(KEY_MAPPINGS_INIT, true).commit();
    }

    /** Back to the built-in assignments for the US 4K Max remote (Prime Video 1, Netflix 2, Disney+ 3, Peacock 4). */
    static void resetMappings(Context ctx) {
        SharedPreferences p = prefs(ctx);
        SharedPreferences.Editor e = p.edit();
        removeAllMappings(p, e);
        for (Map.Entry<String, Integer> d : ButtonRules.DEFAULT_MAPPINGS.entrySet()) {
            e.putInt(MAP + d.getKey(), d.getValue());
            e.putString(LABEL + d.getKey(), ButtonRules.describe(d.getKey()));
        }
        e.putBoolean(KEY_MAPPINGS_INIT, true).commit();
    }

    static void clearMappings(Context ctx) {
        SharedPreferences p = prefs(ctx);
        SharedPreferences.Editor e = p.edit();
        removeAllMappings(p, e);
        e.putBoolean(KEY_MAPPINGS_INIT, true).commit();
    }

    private static void removeAllMappings(SharedPreferences p, SharedPreferences.Editor e) {
        for (String k : p.getAll().keySet()) {
            if (k.startsWith(MAP) || k.startsWith(LABEL)) {
                e.remove(k);
            }
        }
    }

    static String inputName(int input) {
        return input >= 1 && input <= 4 ? "HDMI " + input : "nothing (button forgotten)";
    }
}
