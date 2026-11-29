package io.github.theseaofash.hdmibuttons;

import android.Manifest;
import android.accessibilityservice.AccessibilityService;
import android.content.pm.PackageManager;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.accessibility.AccessibilityEvent;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Runs as an accessibility service so Fire OS keeps it alive and restarts it after a reboot.
 * Button presses come from the system log ({@link LogWatcher}); accessibility window events are
 * only used to time closing the App Store page a button opens.
 */
public class ButtonService extends AccessibilityService implements LogWatcher.Listener {

    static final String TAG = "HdmiButtons";

    private static final long DEBOUNCE_MS = 1000;
    /** How long after a press we're still willing to close the page it opened. */
    private static final long DISMISS_WINDOW_MS = 6000;
    /** Back this long after the page's window shows, so it has input focus by then. */
    private static final long WINDOW_BACK_DELAY_MS = 400;
    /** If no window event follows the page's START line, Back this long after the START instead. */
    private static final long FALLBACK_BACK_DELAY_MS = 1000;

    static volatile ButtonService instance;
    static volatile boolean running;
    static volatile String lastButton = "none yet";
    static volatile String lastResult = "none yet";
    static volatile String learnStatus = "";

    private final Handler main = new Handler(Looper.getMainLooper());
    private final Map<String, Long> lastPress = new HashMap<>();
    private LogWatcher watcher;
    private ExecutorService net;

    // Learning (guarded by "this").
    private long learnDeadline;      // uptime ms; 0 = not learning
    private int learnInput;

    // Closing the page a press opened (guarded by "this").
    private int pressId;
    private long dismissDeadline;    // uptime ms; 0 = nothing to close
    private boolean pageStarted;     // the App Store details page (or the app) has started since the press
    private boolean windowSeen;      // a window event arrived after that

    @Override
    protected void onServiceConnected() {
        EventLog.init(this);
        instance = this;
        running = true;
        net = Executors.newSingleThreadExecutor();
        watcher = new LogWatcher(this);
        watcher.start();
        boolean logs = checkSelfPermission(Manifest.permission.READ_LOGS) == PackageManager.PERMISSION_GRANTED;
        EventLog.add("service connected; READ_LOGS " + (logs ? "granted" : "MISSING - buttons can't be seen"));
    }

    @Override
    public void onDestroy() {
        running = false;
        instance = null;
        if (watcher != null) {
            watcher.stop();
        }
        if (net != null) {
            net.shutdownNow();
        }
        super.onDestroy();
    }

    @Override
    public void onInterrupt() {
    }

    // ---- Learning ------------------------------------------------------------------------------

    /** The next remote app-button press within {@code timeoutMs} gets assigned to {@code input} (0 = forget it). */
    void startLearning(int input, long timeoutMs) {
        synchronized (this) {
            learnDeadline = SystemClock.uptimeMillis() + timeoutMs;
            learnInput = input;
        }
        learnStatus = "Waiting for a remote app button (→ " + Config.inputName(input) + ")...";
        EventLog.add("learning: next button press -> " + Config.inputName(input));
        main.postDelayed(() -> {
            synchronized (this) {
                if (learnDeadline == 0 || SystemClock.uptimeMillis() < learnDeadline) {
                    return;
                }
                learnDeadline = 0;
            }
            learnStatus = "Learning timed out - no app button was pressed.";
            EventLog.add("learning timed out");
        }, timeoutMs + 50);
    }

    void cancelLearning() {
        synchronized (this) {
            learnDeadline = 0;
        }
        learnStatus = "";
    }

    synchronized boolean isLearning() {
        return learnDeadline != 0 && SystemClock.uptimeMillis() <= learnDeadline;
    }

    // ---- Presses -------------------------------------------------------------------------------

    @Override
    public void onButton(String marker) {
        handlePress(marker, true);
    }

    /**
     * A remote button press. {@code doSwitch} false is used by the SIMULATE command to test learning
     * and page closing without switching the sync box.
     */
    void handlePress(String marker, boolean doSwitch) {
        long now = SystemClock.uptimeMillis();
        synchronized (lastPress) {
            Long last = lastPress.get(marker);
            if (last != null && now - last < DEBOUNCE_MS) {
                return;
            }
            lastPress.put(marker, now);
        }

        int learnTo = -1;
        synchronized (this) {
            if (learnDeadline != 0 && now <= learnDeadline) {
                learnTo = learnInput;
                learnDeadline = 0;
            }
        }
        Config cfg = Config.load(this);
        if (learnTo >= 0) {
            String label = cfg.labelFor(marker);
            Config.setMapping(this, marker, learnTo, label);
            learnStatus = "Learned: " + label + " → " + Config.inputName(learnTo);
            EventLog.add("learned " + marker + " (" + label + ") -> " + Config.inputName(learnTo));
            armDismiss(now, cfg);
            return;
        }

        int input = cfg.inputFor(marker);
        String label = cfg.labelFor(marker);
        if (input < 1) {
            // Not assigned: leave the button doing what it normally does.
            EventLog.add("button " + label + " [" + marker + "] not assigned - left alone");
            return;
        }
        armDismiss(now, cfg);
        lastButton = label + " → HDMI " + input + " at " + clock();
        if (!doSwitch) {
            EventLog.add("simulated " + label + " [" + marker + "] (HDMI " + input + ", not switched)");
            return;
        }
        EventLog.add("button " + label + " [" + marker + "] -> HDMI " + input);

        if (!cfg.isComplete()) {
            lastResult = "Govee API key / device not set (run the configure script)";
            EventLog.add(lastResult);
            toast("HDMI Buttons: " + lastResult);
            return;
        }
        net.execute(() -> {
            long t0 = SystemClock.uptimeMillis();
            GoveeClient.Result r = GoveeClient.switchInput(cfg.apiKey, cfg.sku, cfg.device, input);
            long ms = SystemClock.uptimeMillis() - t0;
            lastResult = (r.ok ? "OK" : "FAILED") + " HDMI " + input + " in " + ms + " ms at " + clock()
                    + (r.ok ? "" : " - " + r.message);
            if (r.ok) {
                EventLog.add("switched to HDMI " + input + " in " + ms + " ms"
                        + (r.message.contains("(retried") ? " " + r.message.substring(r.message.indexOf("(retried")) : ""));
            } else {
                EventLog.add("switch to HDMI " + input + " failed: " + r.message);
                toast("HDMI switch failed: " + r.message);
            }
        });
    }

    // ---- Closing the page a press opens -----------------------------------------------------
    // A press first shows the App Store's pass-through window, then the details page. Back is only
    // sent once the details page has started (seen in the log) and its window has appeared.

    private void armDismiss(long now, Config cfg) {
        if (!cfg.dismiss) {
            return;
        }
        synchronized (this) {
            pressId++;
            dismissDeadline = now + DISMISS_WINDOW_MS;
            pageStarted = false;
            windowSeen = false;
        }
    }

    @Override
    public void onDestinationStarted(String component) {
        int id;
        synchronized (this) {
            if (!dismissPending() || pageStarted) {
                return;
            }
            pageStarted = true;
            id = pressId;
        }
        EventLog.add("page started: " + component);
        main.postDelayed(() -> dismiss(id, "no window event after start"), FALLBACK_BACK_DELAY_MS);
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent e) {
        if (e.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED || e.getPackageName() == null) {
            return;
        }
        String pkg = e.getPackageName().toString();
        if (!ButtonRules.DESTINATION_PACKAGES.contains(pkg)) {
            return;
        }
        String cls = e.getClassName() == null ? "?" : e.getClassName().toString();
        int id;
        synchronized (this) {
            if (!dismissPending() || !pageStarted || windowSeen) {
                return;
            }
            windowSeen = true;
            id = pressId;
        }
        main.postDelayed(() -> dismiss(id, "window " + pkg + "/" + cls), WINDOW_BACK_DELAY_MS);
    }

    private void dismiss(int id, String why) {
        synchronized (this) {
            if (id != pressId || !dismissPending()) {
                return;
            }
            dismissDeadline = 0;
        }
        boolean sent = performGlobalAction(GLOBAL_ACTION_BACK);
        EventLog.add("closing page (" + why + "): back " + (sent ? "sent" : "FAILED"));
    }

    /** Call with "this" held. */
    private boolean dismissPending() {
        return dismissDeadline != 0 && SystemClock.uptimeMillis() <= dismissDeadline;
    }

    private void toast(String msg) {
        main.post(() -> Toast.makeText(getApplicationContext(), msg, Toast.LENGTH_LONG).show());
    }

    static String clock() {
        return new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
    }
}
