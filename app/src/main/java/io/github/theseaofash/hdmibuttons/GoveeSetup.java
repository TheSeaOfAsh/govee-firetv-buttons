package io.github.theseaofash.hdmibuttons;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONException;

import java.util.ArrayList;
import java.util.List;

/** Finds the sync box on the Govee account and saves it. Blocking: call off the main thread. */
final class GoveeSetup {

    private GoveeSetup() {
    }

    /**
     * Looks up the account's devices that support HDMI input switching. Saves the one to use and
     * returns a one-line result. {@code preferred} (device ID, optional) picks among several.
     */
    static String discover(Context ctx, String apiKey, String preferred) {
        GoveeClient.Result r = GoveeClient.listDevices(apiKey);
        if (!r.ok) {
            return "Govee device lookup failed: " + r.message;
        }
        List<GoveeClient.Device> all;
        try {
            all = GoveeClient.parseDevices(r.body);
        } catch (JSONException e) {
            return "Govee device lookup: unexpected response (" + e.getMessage() + ")";
        }
        List<GoveeClient.Device> boxes = new ArrayList<>();
        for (GoveeClient.Device d : all) {
            if (d.hdmiSource && (preferred == null || preferred.isEmpty() || preferred.equalsIgnoreCase(d.id))) {
                boxes.add(d);
            }
        }
        if (boxes.size() == 1) {
            GoveeClient.Device d = boxes.get(0);
            SharedPreferences.Editor e = Config.prefs(ctx).edit();
            e.putString(Config.KEY_DEVICE, d.id).putString(Config.KEY_SKU, d.sku).putString(Config.KEY_DEVICE_NAME, d.name);
            e.commit();
            String msg = "Found " + d;
            EventLog.add("govee: " + msg);
            return msg;
        }
        if (boxes.isEmpty()) {
            StringBuilder b = new StringBuilder("No device on this Govee account supports HDMI input switching (hdmiSource).");
            if (!all.isEmpty()) {
                b.append(" Devices found: ");
                for (int i = 0; i < all.size(); i++) {
                    b.append(i == 0 ? "" : ", ").append(all.get(i));
                }
            }
            return b.toString();
        }
        StringBuilder b = new StringBuilder("Several sync boxes found - run configure again with the device ID to use: ");
        for (int i = 0; i < boxes.size(); i++) {
            b.append(i == 0 ? "" : ", ").append(boxes.get(i));
        }
        return b.toString();
    }
}
