package io.github.theseaofash.hdmibuttons;

import android.content.Context;
import android.util.Log;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Small persistent log in the app's files dir, because the Fire TV's system log only keeps about a
 * minute of history. Read it over ADB with the EVENTS broadcast (scripts: events).
 */
final class EventLog {

    private static final long MAX_BYTES = 64 * 1024;
    private static File file;

    private EventLog() {
    }

    static synchronized void init(Context ctx) {
        if (file == null) {
            file = new File(ctx.getApplicationContext().getFilesDir(), "events.log");
        }
    }

    static synchronized void add(String msg) {
        Log.i(ButtonService.TAG, msg);
        if (file == null) {
            return;
        }
        String line = new SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US).format(new Date()) + "  " + msg + "\n";
        try {
            if (file.length() > MAX_BYTES) {
                trim();
            }
            try (FileOutputStream out = new FileOutputStream(file, true)) {
                out.write(line.getBytes(StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            Log.w(ButtonService.TAG, "event log write failed", e);
        }
    }

    /** Last {@code max} lines, oldest first. */
    static synchronized String tail(int max) {
        if (file == null || !file.exists()) {
            return "";
        }
        try {
            String all = new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            String[] lines = all.split("\n");
            StringBuilder b = new StringBuilder();
            for (int i = Math.max(0, lines.length - max); i < lines.length; i++) {
                b.append(lines[i]).append('\n');
            }
            return b.toString();
        } catch (IOException e) {
            return "";
        }
    }

    private static void trim() throws IOException {
        byte[] all = Files.readAllBytes(file.toPath());
        int from = all.length / 2;
        while (from < all.length && all[from] != '\n') {
            from++;
        }
        try (FileOutputStream out = new FileOutputStream(file, false)) {
            if (from + 1 < all.length) {
                out.write(all, from + 1, all.length - from - 1);
            }
        }
    }
}
