package com.felix.shortsguard;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import org.json.JSONObject;

public final class MainActivity extends Activity {
    private final Handler handler = new Handler();
    private TextView status;
    private Button toggle;
    private final Runnable refresh = new Runnable() {
        @Override public void run() { update(); handler.postDelayed(this, 1000); }
    };
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        ScrollView scroll = new ScrollView(this);
        LinearLayout body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL); body.setPadding(dp(42), dp(24), dp(42), dp(24)); scroll.addView(body);
        body.addView(text("Shorts Guard 0.3.3", 29, Color.rgb(128, 203, 196)));
        body.addView(text("Official YouTube · local visual detection", 18, Color.WHITE));
        status = text("", 16, Color.LTGRAY); body.addView(status);
        button(body, "Enable accessibility service", new View.OnClickListener() {
            @Override public void onClick(View v) { startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)); }
        });
        button(body, "Open YouTube", new View.OnClickListener() {
            @Override public void onClick(View v) {
                Intent intent = getPackageManager().getLeanbackLaunchIntentForPackage(GuardService.YOUTUBE);
                if (intent != null) startActivity(intent);
                else Toast.makeText(MainActivity.this, "YouTube TV app not found", Toast.LENGTH_LONG).show();
            }
        });
        toggle = button(body, "Enable blocking", new View.OnClickListener() {
            @Override public void onClick(View v) {
                try {
                    if (GuardService.current == null) throw new IllegalStateException("Enable the accessibility service first");
                    boolean blocking = GuardService.prefs(MainActivity.this).getBoolean("blocking", false);
                    GuardService.current.mode(!blocking); update();
                } catch (Exception e) { Toast.makeText(MainActivity.this, e.getMessage(), Toast.LENGTH_LONG).show(); }
            }
        });
        body.addView(text("Complete the Short, normal-video and advert checks from your computer once before enabling blocking. See START-HERE.md in the download.", 15, Color.LTGRAY));
        body.addView(text("Recognizes the supplied Shorts layout when its controls are visible. It may miss changed layouts. New installations start paused. Screen frames stay in memory and are discarded; a report saves an image only when you request it. No Internet access.", 14, Color.LTGRAY));
        setContentView(scroll);
    }
    @Override public void onResume() { super.onResume(); handler.post(refresh); }
    @Override public void onPause() { handler.removeCallbacks(refresh); super.onPause(); }
    private void update() {
        if (status == null) return;
        try {
            if (GuardService.current == null) {
                status.setText("Service off\nEnable Shorts Guard in Accessibility.");
                toggle.setEnabled(false); return;
            }
            JSONObject s = GuardService.current.status(), c = s.getJSONObject("checks"), frame = s.getJSONObject("current");
            boolean blocking = "block".equals(s.getString("mode"));
            status.setText("Mode: " + (blocking ? "blocking" : "observation — no Back actions")
                + "\nCurrent: " + frame.getString("state") + "\n" + frame.getString("reason")
                + "\nChecks: Short " + mark(c.getBoolean("short")) + " · Normal " + mark(c.getBoolean("normal"))
                + " · Advert " + mark(c.getBoolean("ad")));
            toggle.setText(blocking ? "Pause blocking" : "Enable blocking");
            toggle.setEnabled(blocking || c.getBoolean("ready"));
        } catch (Exception e) { status.setText("Status unavailable; re-open the app"); }
    }
    private String mark(boolean passed) { return passed ? "✓" : "pending"; }
    private int dp(int n) { return Math.round(n * getResources().getDisplayMetrics().density); }
    private TextView text(String value, int size, int color) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        t.setPadding(0, dp(5), 0, dp(5)); return t;
    }
    private Button button(LinearLayout body, String title, View.OnClickListener listener) {
        Button b = new Button(this); b.setText(title); b.setAllCaps(false); b.setOnClickListener(listener);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(520), dp(48)); p.setMargins(0, dp(3), 0, dp(3));
        body.addView(b, p); return b;
    }
}
