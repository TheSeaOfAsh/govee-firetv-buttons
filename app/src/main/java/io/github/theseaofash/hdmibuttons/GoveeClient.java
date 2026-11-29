package io.github.theseaofash.hdmibuttons;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** Govee cloud OpenAPI: switching the sync box input (capability mode / hdmiSource) and finding the device. */
final class GoveeClient {

    static final String CONTROL_URL = "https://openapi.api.govee.com/router/api/v1/device/control";
    static final String DEVICES_URL = "https://openapi.api.govee.com/router/api/v1/user/devices";

    static final class Result {
        final boolean ok;
        final boolean retryable;
        final String message;
        final String body;

        Result(boolean ok, boolean retryable, String message, String body) {
            this.ok = ok;
            this.retryable = retryable;
            this.message = message;
            this.body = body;
        }
    }

    /** A device on the Govee account. */
    static final class Device {
        final String sku;
        final String id;
        final String name;
        final boolean hdmiSource;

        Device(String sku, String id, String name, boolean hdmiSource) {
            this.sku = sku;
            this.id = id;
            this.name = name;
            this.hdmiSource = hdmiSource;
        }

        @Override
        public String toString() {
            return sku + " '" + name + "' " + id;
        }
    }

    private GoveeClient() {
    }

    /** Blocking; call off the main thread. Retries once on network errors, 429 and 5xx. */
    static Result switchInput(String apiKey, String sku, String device, int input) {
        String body = buildBody(sku, device, input, UUID.randomUUID().toString());
        Result first = request("POST", CONTROL_URL, apiKey, body);
        if (first.ok || !first.retryable) {
            return first;
        }
        try {
            Thread.sleep(400);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return first;
        }
        Result second = request("POST", CONTROL_URL, apiKey, body);
        return new Result(second.ok, second.retryable,
                second.message + " (retried; first attempt: " + first.message + ")", second.body);
    }

    /** Blocking. Lists the account's devices; the result's body holds the raw JSON. */
    static Result listDevices(String apiKey) {
        return request("GET", DEVICES_URL, apiKey, null);
    }

    static String buildBody(String sku, String device, int input, String requestId) {
        return "{\"requestId\":\"" + json(requestId) + "\","
                + "\"payload\":{\"sku\":\"" + json(sku) + "\",\"device\":\"" + json(device) + "\","
                + "\"capability\":{\"type\":\"devices.capabilities.mode\",\"instance\":\"hdmiSource\",\"value\":" + input + "}}}";
    }

    /** Govee answers HTTP 200 with {"code":200,"msg":"success",...} when the request was accepted. */
    static boolean responseOk(int httpCode, String body) {
        return httpCode == 200 && body != null && body.replace(" ", "").contains("\"code\":200");
    }

    /** Devices from a user/devices response; {@link Device#hdmiSource} tells which can switch inputs. */
    static List<Device> parseDevices(String body) throws JSONException {
        List<Device> out = new ArrayList<>();
        JSONArray data = new JSONObject(body).optJSONArray("data");
        if (data == null) {
            return out;
        }
        for (int i = 0; i < data.length(); i++) {
            JSONObject d = data.getJSONObject(i);
            boolean hdmi = false;
            JSONArray caps = d.optJSONArray("capabilities");
            if (caps != null) {
                for (int j = 0; j < caps.length(); j++) {
                    JSONObject c = caps.getJSONObject(j);
                    if ("devices.capabilities.mode".equals(c.optString("type"))
                            && "hdmiSource".equals(c.optString("instance"))) {
                        hdmi = true;
                    }
                }
            }
            out.add(new Device(d.optString("sku"), d.optString("device"), d.optString("deviceName"), hdmi));
        }
        return out;
    }

    private static Result request(String method, String url, String apiKey, String body) {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(4000);
            c.setReadTimeout(6000);
            c.setRequestMethod(method);
            c.setRequestProperty("Govee-API-Key", apiKey);
            if (body != null) {
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                c.setFixedLengthStreamingMode(bytes.length);
                try (OutputStream os = c.getOutputStream()) {
                    os.write(bytes);
                }
            }
            int code = c.getResponseCode();
            // Reading the body to the end (without disconnect()) lets the connection be reused, so later
            // presses skip the TLS handshake.
            String resp = read(code >= 400 ? c.getErrorStream() : c.getInputStream());
            boolean ok = responseOk(code, resp);
            boolean retryable = code == 429 || code >= 500;
            return new Result(ok, retryable, "HTTP " + code + " " + truncate(resp, 160), resp);
        } catch (IOException e) {
            if (c != null) {
                c.disconnect();   // don't reuse a broken connection
            }
            return new Result(false, true, e.getClass().getSimpleName() + ": " + e.getMessage(), "");
        }
    }

    private static String read(InputStream in) throws IOException {
        if (in == null) {
            return "";
        }
        try (InputStream is = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0 && out.size() < 512 * 1024) {
                out.write(buf, 0, n);
            }
            return out.toString("UTF-8");
        }
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }

    static String json(String s) {
        StringBuilder b = new StringBuilder(s.length() + 8);
        for (int i = 0; i < s.length(); i++) {
            char ch = s.charAt(i);
            switch (ch) {
                case '"': b.append("\\\""); break;
                case '\\': b.append("\\\\"); break;
                case '\n': b.append("\\n"); break;
                case '\r': b.append("\\r"); break;
                case '\t': b.append("\\t"); break;
                default:
                    if (ch < 0x20) {
                        b.append(String.format("\\u%04x", (int) ch));
                    } else {
                        b.append(ch);
                    }
            }
        }
        return b.toString();
    }
}
