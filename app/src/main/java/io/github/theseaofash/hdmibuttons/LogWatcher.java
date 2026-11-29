package io.github.theseaofash.hdmibuttons;

import android.os.SystemClock;
import android.util.Log;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.TimeZone;

/** Follows the system log (needs READ_LOGS) and reports remote app-button presses. */
final class LogWatcher {

    interface Listener {
        /** A remote app-button was pressed. Called on the watcher thread. */
        void onButton(String marker);

        /** The App Store page (or app) a button opens has started. Called on the watcher thread. */
        void onDestinationStarted(String component);
    }

    /** Ignore lines older than this, e.g. the one line "-T 1" replays when logcat (re)starts. */
    private static final long STALE_MS = 10_000;

    private final Listener listener;
    private volatile boolean running;
    private volatile Process process;
    private Thread thread;

    LogWatcher(Listener listener) {
        this.listener = listener;
    }

    synchronized void start() {
        if (running) {
            return;
        }
        running = true;
        thread = new Thread(this::loop, "hdmi-logwatcher");
        thread.setDaemon(true);
        thread.start();
    }

    synchronized void stop() {
        running = false;
        Process p = process;
        if (p != null) {
            p.destroy();
        }
        if (thread != null) {
            thread.interrupt();
        }
    }

    private void loop() {
        while (running) {
            Process p = null;
            try {
                p = new ProcessBuilder("/system/bin/logcat", "-T", "1", "-b", "main", "-b", "system",
                        "-v", "threadtime", "-v", "uid", "ActivityTaskManager:I", "*:S")
                        .redirectErrorStream(true)
                        .start();
                process = p;
                Log.i(ButtonService.TAG, "log watcher started");
                BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream()));
                String line;
                while (running && (line = r.readLine()) != null) {
                    handle(line);
                }
            } catch (IOException e) {
                Log.w(ButtonService.TAG, "log watcher error", e);
            } catch (RuntimeException e) {
                Log.e(ButtonService.TAG, "log watcher crashed on a line", e);
            } finally {
                if (p != null) {
                    p.destroy();
                }
                process = null;
            }
            if (running) {
                Log.w(ButtonService.TAG, "logcat ended; restarting in 2 s");
                SystemClock.sleep(2000);
            }
        }
    }

    private void handle(String line) {
        ButtonRules.Start s = ButtonRules.parse(line);
        if (s == null) {
            return;
        }
        long now = System.currentTimeMillis();
        long t = ButtonRules.timestampMillis(s.timestamp, now, TimeZone.getDefault());
        if (t > 0 && Math.abs(now - t) > STALE_MS) {
            return;
        }
        String marker = ButtonRules.markerOf(s);
        if (marker != null) {
            listener.onButton(marker);
        }
        if (ButtonRules.isButtonDestination(s)) {
            listener.onDestinationStarted(s.component());
        }
    }
}
