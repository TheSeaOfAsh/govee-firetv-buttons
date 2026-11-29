package io.github.theseaofash.hdmibuttons;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.TypedValue;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** On-TV page: status, learning buttons, and test switches. */
public class StatusActivity extends Activity {

    private final ExecutorService net = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            ButtonService s = ButtonService.instance;
            if (s != null && s.isLearning()) {
                handler.postDelayed(this, 700);
            }
        }
    };
    private TextView status;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        int pad = dp(36);

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setPadding(pad, pad, pad, pad);

        TextView title = new TextView(this);
        title.setText(R.string.app_name);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 28);
        col.addView(title);

        LinearLayout learnRow = row(col, "Learn: the next app button you press switches to");
        for (int i = 1; i <= 4; i++) {
            final int input = i;
            addButton(learnRow, "HDMI " + i, v -> learn(input));
        }
        addButton(learnRow, "Forget it", v -> learn(0));

        LinearLayout testRow = row(col, "Test the sync box now");
        for (int i = 1; i <= 4; i++) {
            final int input = i;
            addButton(testRow, "HDMI " + i, v -> test(input));
        }

        LinearLayout manageRow = row(col, "Buttons");
        addButton(manageRow, "Restore defaults", v -> {
            Config.resetMappings(this);
            ButtonService.learnStatus = "Restored the default buttons.";
            refresh();
        });
        addButton(manageRow, "Remove all", v -> {
            Config.clearMappings(this);
            ButtonService.learnStatus = "Removed all button assignments.";
            refresh();
        });
        addButton(manageRow, "Refresh", v -> refresh());

        status = new TextView(this);
        status.setTextSize(TypedValue.COMPLEX_UNIT_SP, 17);
        status.setPadding(0, dp(18), 0, 0);
        status.setLineSpacing(0, 1.15f);
        col.addView(status);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(col);
        setContentView(scroll);
        learnRow.getChildAt(1).requestFocus();
    }

    @Override
    protected void onResume() {
        super.onResume();
        EventLog.init(this);
        refresh();
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        handler.removeCallbacks(ticker);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        net.shutdownNow();
        super.onDestroy();
    }

    private void learn(int input) {
        ButtonService s = ButtonService.instance;
        if (s == null) {
            ButtonService.learnStatus = "The background service isn't running - see setup.";
            refresh();
            return;
        }
        s.startLearning(input, 20_000);
        refresh();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    private void test(int input) {
        Config c = Config.load(this);
        if (!c.isComplete()) {
            ButtonService.lastResult = "Govee API key / sync box not set (run the configure script)";
            refresh();
            return;
        }
        ButtonService.lastResult = "testing HDMI " + input + "...";
        refresh();
        net.execute(() -> {
            GoveeClient.Result r = GoveeClient.switchInput(c.apiKey, c.sku, c.device, input);
            ButtonService.lastResult = "Test HDMI " + input + ": " + (r.ok ? "OK" : "FAILED - " + r.message)
                    + " at " + ButtonService.clock();
            runOnUiThread(this::refresh);
        });
    }

    private void refresh() {
        Config c = Config.load(this);
        boolean logs = checkSelfPermission(Manifest.permission.READ_LOGS) == PackageManager.PERMISSION_GRANTED;
        String enabled = Settings.Secure.getString(getContentResolver(), Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        boolean listed = enabled != null && enabled.contains(getPackageName() + "/");
        StringBuilder t = new StringBuilder();
        String learn = ButtonService.learnStatus;
        if (!learn.isEmpty()) {
            t.append(">> ").append(learn).append("\n\n");
        }
        t.append("Background service: ").append(ButtonService.running ? "running" : (listed ? "enabled, not running yet" : "NOT ENABLED (see setup)"))
                .append("\nLog access (READ_LOGS): ").append(logs ? "granted" : "MISSING (see setup)")
                .append("\nSync box: ").append(c.deviceSummary()).append("   API key: ").append(c.maskedKey())
                .append("\nClose the page a button opens: ").append(c.dismiss ? "yes" : "no")
                .append("\n\nAssigned buttons:\n  ").append(c.mappingSummary("\n  "))
                .append("\n\nLast button: ").append(ButtonService.lastButton)
                .append("\nLast result: ").append(ButtonService.lastResult);
        String recent = EventLog.tail(8);
        if (!recent.isEmpty()) {
            t.append("\n\nRecent events:\n").append(recent);
        }
        status.setText(t);
    }

    private LinearLayout row(LinearLayout parent, String caption) {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, dp(10), 0, 0);
        TextView label = new TextView(this);
        label.setText(caption);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        label.setPadding(0, 0, dp(12), 0);
        row.addView(label);
        parent.addView(row);
        return row;
    }

    private void addButton(LinearLayout row, String text, View.OnClickListener onClick) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setOnClickListener(onClick);
        row.addView(b);
    }

    private int dp(int v) {
        return (int) TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, getResources().getDisplayMetrics());
    }
}
