package io.github.theseaofash.hdmibuttons;

import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Recognises Fire TV remote app-button presses in ActivityTaskManager log lines.
 *
 * <p>Each press is reduced to a <em>marker</em> that identifies the button:
 * <ul>
 *   <li>{@code tag:r_btn_app_12}: the button opened an App Store link with that click-stream tag
 *       (most app buttons, whether or not the app is installed)</li>
 *   <li>{@code lib:deeplink_prime_video}: an App Store library deep link (the Prime Video button)</li>
 *   <li>{@code app:com.netflix.ninja}: the button launched an installed app directly</li>
 * </ul>
 *
 * <p>Pure Java (no android.* imports) so it can be unit tested on the JVM with real captured lines.
 */
public final class ButtonRules {

    /** Buttons of the US Alexa Voice Remote Enhanced (Fire TV Stick 4K Max, 2nd gen), mapped to inputs 1-4. */
    public static final Map<String, Integer> DEFAULT_MAPPINGS;

    private static final Map<String, String> KNOWN_LABELS;

    static {
        Map<String, Integer> m = new LinkedHashMap<>();
        m.put("lib:deeplink_prime_video", 1);
        m.put("tag:r_btn_app_1", 2);
        m.put("app:com.netflix.ninja", 2);
        m.put("tag:r_btn_app_12", 3);
        m.put("tag:r_btn_app_77", 4);
        DEFAULT_MAPPINGS = Collections.unmodifiableMap(m);

        Map<String, String> l = new HashMap<>();
        l.put("lib:deeplink_prime_video", "Prime Video");
        l.put("tag:r_btn_app_1", "Netflix");
        l.put("app:com.netflix.ninja", "Netflix (app installed)");
        l.put("tag:r_btn_app_12", "Disney+");
        l.put("tag:r_btn_app_77", "Peacock");
        KNOWN_LABELS = Collections.unmodifiableMap(l);
    }

    /** Packages a remote app-button can bring to the front: the App Store page, or an installed app. */
    public static final Set<String> DESTINATION_PACKAGES = Collections.unmodifiableSet(new HashSet<>(Arrays.asList(
            "com.amazon.venezia",            // Amazon Appstore (shows the app's page when it isn't installed)
            "com.netflix.ninja",
            "com.amazon.firebat",            // Prime Video
            "com.disney.disneyplus",
            "com.peacocktv.peacockandroid",
            "com.hulu.plus",
            "com.amazon.firetv.youtube",
            "com.cbs.ott",                   // Paramount+
            "com.wbd.stream",                // Max
            "com.apple.atve.amazon.appletv")));

    /** One parsed "START u0 {...} from uid N" line. */
    public static final class Start {
        /** "MM-dd HH:mm:ss.SSS" in device local time. */
        public final String timestamp;
        /** Uid that wrote the log line; system_server is "1000" (or "system" if logcat prints names). */
        public final String writerUid;
        /** Intent description inside the braces. */
        public final String intent;
        /** Uid that asked for the activity to start ("from uid N"). */
        public final int callerUid;

        Start(String timestamp, String writerUid, String intent, int callerUid) {
            this.timestamp = timestamp;
            this.writerUid = writerUid;
            this.intent = intent;
            this.callerUid = callerUid;
        }

        public boolean writtenBySystemServer() {
            return "1000".equals(writerUid) || "system".equals(writerUid);
        }

        public String component() {
            return field(intent, "cmp=");
        }
    }

    // logcat -v threadtime -v uid, e.g.
    // 11-27 14:11:09.770  1000   679   911 I ActivityTaskManager: START u0 {act=... cmp=...} from uid 1000
    private static final Pattern START_LINE = Pattern.compile(
            "^(\\d\\d-\\d\\d \\d\\d:\\d\\d:\\d\\d\\.\\d{3})\\s+(\\S+)\\s+\\d+\\s+\\d+\\s+I\\s+ActivityTaskManager\\s*:\\s+"
                    + "START u0 \\{(.*)\\} from uid (\\d{1,9})\\s*$");

    private ButtonRules() {
    }

    /** Returns the parsed line, or null if it isn't an ActivityTaskManager START line. */
    public static Start parse(String line) {
        if (line == null || !line.contains("START u0")) {
            return null;
        }
        Matcher m = START_LINE.matcher(line);
        if (!m.matches()) {
            return null;
        }
        return new Start(m.group(1), m.group(2), m.group(3), Integer.parseInt(m.group(4)));
    }

    /**
     * The marker for a remote app-button press, or null if this START wasn't one.
     *
     * <p>Only lines written by system_server for a request from the system uid count, so another app
     * can't trigger a switch by logging a look-alike line or by opening the same App Store link itself.
     */
    public static String markerOf(Start s) {
        if (s == null || !s.writtenBySystemServer() || s.callerUid != 1000) {
            return null;
        }
        String cmp = s.component();
        if (cmp == null) {
            return null;
        }
        if (cmp.startsWith("com.amazon.venezia/")) {
            String dat = field(s.intent, "dat=");
            if (dat == null || !dat.startsWith("amzns://apps/android?")) {
                return null;
            }
            Map<String, String> q = query(dat.substring(dat.indexOf('?') + 1));
            String tag = q.get("clickStreamReftag");
            if (tag != null && tag.startsWith("r_btn_")) {
                return "tag:" + tag;
            }
            String lib = q.get("libraryItemId");
            if (lib != null && lib.startsWith("deeplink_")) {
                return "lib:" + lib;
            }
            return null;
        }
        // Some buttons launch their app directly when it's installed (Netflix does): category LAUNCHER,
        // requested by the system uid. A launcher tile uses LEANBACK_LAUNCHER and the launcher's own uid.
        if (s.intent.contains("act=android.intent.action.MAIN")
                && s.intent.contains("cat=[android.intent.category.LAUNCHER]")) {
            int slash = cmp.indexOf('/');
            return slash > 0 ? "app:" + cmp.substring(0, slash) : null;
        }
        return null;
    }

    /** A readable name for a marker: the known button name, or the marker itself. */
    public static String describe(String marker) {
        String known = KNOWN_LABELS.get(marker);
        if (known != null) {
            return known;
        }
        if (marker.startsWith("app:")) {
            return marker.substring(4) + " (app)";
        }
        return "Button " + marker;
    }

    /**
     * True if this START brings up the page a button ends on: the App Store details page, or the app
     * itself when installed. Not the App Store's pass-through activities (.pdi., .deeplink.).
     */
    public static boolean isButtonDestination(Start s) {
        String cmp = s == null ? null : s.component();
        if (cmp == null) {
            return false;
        }
        int slash = cmp.indexOf('/');
        String pkg = slash < 0 ? cmp : cmp.substring(0, slash);
        if ("com.amazon.venezia".equals(pkg)) {
            return cmp.contains("/.details.");
        }
        return DESTINATION_PACKAGES.contains(pkg) || (s.callerUid == 1000 && s.intent.contains("cat=[android.intent.category.LAUNCHER]"));
    }

    /**
     * Epoch millis for a logcat "MM-dd HH:mm:ss.SSS" stamp, taking the year that puts it nearest to now.
     * Returns -1 if it can't be parsed.
     */
    public static long timestampMillis(String stamp, long now, TimeZone tz) {
        SimpleDateFormat f = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US);
        f.setTimeZone(tz);
        f.setLenient(false);
        Calendar c = Calendar.getInstance(tz);
        c.setTimeInMillis(now);
        int year = c.get(Calendar.YEAR);
        try {
            long t = f.parse(year + "-" + stamp).getTime();
            if (t - now > 180L * 24 * 3600 * 1000) {
                // e.g. a 31 Dec line read on 1 Jan
                t = f.parse((year - 1) + "-" + stamp).getTime();
            }
            return t;
        } catch (ParseException e) {
            return -1;
        }
    }

    /** Value of a "key=value" token in an intent description, or null. */
    static String field(String intent, String key) {
        int i = intent.indexOf(key);
        while (i > 0 && intent.charAt(i - 1) != ' ') {
            i = intent.indexOf(key, i + 1);
        }
        if (i < 0) {
            return null;
        }
        int start = i + key.length();
        int end = intent.indexOf(' ', start);
        return end < 0 ? intent.substring(start) : intent.substring(start, end);
    }

    static Map<String, String> query(String q) {
        Map<String, String> out = new HashMap<>();
        for (String part : q.split("&")) {
            int eq = part.indexOf('=');
            if (eq > 0) {
                out.put(part.substring(0, eq), part.substring(eq + 1));
            }
        }
        return out;
    }
}
