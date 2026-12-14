package com.felix.shortsguard;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.hardware.HardwareBuffer;
import android.os.Handler;
import android.os.Looper;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.Display;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityManager;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class GuardService extends AccessibilityService {
    static final String YOUTUBE = "com.google.android.youtube.tv", VERSION = "0.3.5";
    // AOSP enforces more than 333 ms between screenshot requests.
    private static final long CAPTURE_INTERVAL = 350, IDLE_INTERVAL = 400, CAPTURE_TIMEOUT = 8000;
    static GuardService current;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final VisualMatcher matcher = new VisualMatcher();
    private final FrameGate gate = new FrameGate();
    private final SetupChecks checks = new SetupChecks();
    private boolean busy, dead;
    private long epoch, requestNumber, requestStarted, retryAt;
    private long captureInterval = CAPTURE_INTERVAL;
    private int youtubeWindow = -1, captureErrors, consecutiveCaptureErrors;
    private String lastError = "None";
    private long lastErrorAt, detectionMs;
    private String state = "WAITING", detail = "Open YouTube", identity = "", reportToken;
    private long lastActionAt;
    private String lastAction = "None";
    private VisualMatcher.Result latest;

    static SharedPreferences prefs(Context c) { return c.getSharedPreferences("guard3", MODE_PRIVATE); }

    @Override protected void onServiceConnected() {
        current = this;
        String version = youtubeVersion();
        identity = version;
        SharedPreferences p = prefs(this);
        if (p.getInt("policyRevision", 0) == 5 && version.equals(p.getString("youtubeVersion", ""))) {
            checks.shorts = p.getBoolean("checkShort", false);
            checks.normal = p.getBoolean("checkNormal", false);
            checks.ad = p.getBoolean("checkAd", false);
        } else clearChecks(version);
        p.edit().putInt("policyRevision", 5).apply();
        // Preserve the user's activation across restarts only with valid checks.
        // New installs and YouTube-version changes always start in observation.
        if (!checks.ready()) p.edit().putBoolean("blocking", false).apply();
        if (!busy) schedulePoll(SystemClock.uptimeMillis());
    }

    private String youtubeVersion() {
        try {
            android.content.pm.PackageInfo info = getPackageManager().getPackageInfo(YOUTUBE, 0);
            return (info.versionName == null ? "unknown" : info.versionName) + " (" + info.getLongVersionCode() + ")";
        }
        catch (Exception e) { return "unavailable"; }
    }

    private void clearChecks(String version) {
        checks.reset(); identity = version;
        prefs(this).edit().putString("youtubeVersion", version).putBoolean("blocking", false)
            .putBoolean("checkShort", false).putBoolean("checkNormal", false).putBoolean("checkAd", false).apply();
    }

    private boolean youtubeIsActive() {
        PowerManager power = (PowerManager) getSystemService(POWER_SERVICE);
        if (power == null || !power.isInteractive()) return false;
        AccessibilityNodeInfo root = null;
        try {
            root = getRootInActiveWindow();
            return root != null && YOUTUBE.contentEquals(root.getPackageName() == null ? "" : root.getPackageName());
        } catch (RuntimeException e) { return false; }
        finally { if (root != null) root.recycle(); }
    }

    @Override public void onAccessibilityEvent(AccessibilityEvent event) {
        if (event == null || event.getEventType() != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return;
        CharSequence pkg = event.getPackageName();
        if (pkg != null) {
            if (YOUTUBE.contentEquals(pkg)) {
                // Repeated state events inside one YouTube window must not starve detection.
                if (youtubeWindow != event.getWindowId() || "NOT_YOUTUBE".equals(state)) {
                    youtubeWindow = event.getWindowId();
                    invalidate("WAITING", "YouTube window changed; waiting for a fresh frame");
                    if (!busy) scheduleNextCapture();
                }
            } else {
                youtubeWindow = -1;
                if (!"NOT_YOUTUBE".equals(state)) invalidate("NOT_YOUTUBE", "Another window is active");
            }
        }
    }

    private void invalidate(String next, String why) {
        epoch++; gate.reset(); latest = null; state = next; detail = why;
    }

    private void schedulePoll(long at) {
        main.removeCallbacks(poll);
        if (!dead) main.postAtTime(poll, at);
    }

    private long nextCaptureAt() {
        return Math.max(requestStarted + captureInterval, retryAt);
    }

    private void scheduleNextCapture() {
        schedulePoll(nextCaptureAt());
    }

    private final Runnable poll = new Runnable() {
        @Override public void run() {
            if (dead) return;
            long now = SystemClock.uptimeMillis();
            if (busy) {
                // This is the watchdog. Successful frames schedule the next request themselves.
                fail(requestNumber, epoch, reportToken, "Capture timed out");
                requestNumber++; // Ignore a late callback from the timed-out request.
                return;
            }
            if (!youtubeIsActive()) {
                youtubeWindow = -1;
                if (!"NOT_YOUTUBE".equals(state)) invalidate("NOT_YOUTUBE", "Open the official YouTube app");
                if (reportToken != null) finishReport(reportToken, null, "YouTube lost focus");
                schedulePoll(now + IDLE_INTERVAL);
                return;
            }
            if (now < nextCaptureAt()) {
                scheduleNextCapture();
                return;
            }
            String version = youtubeVersion();
            if (!version.equals(identity)) { clearChecks(version); invalidate("WAITING", "YouTube changed; repeat setup checks"); }
            busy = true;
            final long generation = epoch, number = ++requestNumber;
            final long requestedAt = requestStarted = SystemClock.uptimeMillis();
            final String token = reportToken;
            schedulePoll(requestedAt + CAPTURE_TIMEOUT);
            try {
                takeScreenshot(Display.DEFAULT_DISPLAY, getMainExecutor(), new TakeScreenshotCallback() {
                    @Override public void onFailure(int code) {
                        if (dead || number != requestNumber) return;
                        if (code == ERROR_TAKE_SCREENSHOT_INTERVAL_TIME_SHORT)
                            captureInterval = Math.min(1500, captureInterval + 150);
                        fail(number, generation, token, "Android screenshot error " + code);
                    }
                    @Override public void onSuccess(final ScreenshotResult result) {
                        final HardwareBuffer buffer = result.getHardwareBuffer();
                        if (dead || number != requestNumber) { buffer.close(); return; }
                        worker.execute(new Runnable() {
                            @Override public void run() {
                                Bitmap hardware = null, software = null, small = null;
                                try {
                                    hardware = Bitmap.wrapHardwareBuffer(buffer, result.getColorSpace());
                                    if (hardware == null) throw new IllegalStateException("No screen buffer");
                                    final int nativeW = hardware.getWidth(), nativeH = hardware.getHeight();
                                    if (Math.abs((double)nativeW / nativeH - 16.0 / 9) > .03)
                                        throw new IllegalStateException("Uncalibrated display aspect ratio");
                                    software = hardware.copy(Bitmap.Config.ARGB_8888, false);
                                    if (software == null) throw new IllegalStateException("Cannot read screen buffer");
                                    small = Bitmap.createScaledBitmap(software, 960, 540, true);
                                    int[] pixels = new int[960 * 540];
                                    small.getPixels(pixels, 0, 960, 0, 0, 960, 540);
                                    final VisualMatcher.Result match = matcher.detect(pixels, 960, 540);
                                    final long capturedAt = result.getTimestamp();
                                    final byte[] image;
                                    if (token != null) {
                                        ByteArrayOutputStream out = new ByteArrayOutputStream();
                                        if (!small.compress(Bitmap.CompressFormat.PNG, 100, out)) throw new IllegalStateException("Cannot encode report");
                                        image = out.toByteArray();
                                    } else image = null;
                                    main.post(new Runnable() {
                                        @Override public void run() {
                                            if (dead || number != requestNumber) return;
                                            busy = false;
                                            retryAt = 0;
                                            scheduleNextCapture();
                                            long now = SystemClock.uptimeMillis();
                                            if (generation != epoch || !youtubeIsActive()) {
                                                if (token != null) finishReport(token, null, "YouTube window changed during capture");
                                                return;
                                            }
                                            if (capturedAt < requestedAt - 50 || !gate.frame(match.matched, match.strong, capturedAt, now)) {
                                                invalidate("WAITING", "Discarded stale frame; waiting for a fresh screen");
                                                if (token != null) finishReport(token, null, detail);
                                                return;
                                            }
                                            consecutiveCaptureErrors = 0;
                                            detectionMs = now - requestedAt;
                                            latest = match;
                                            state = !match.matched ? "NO_MATCH" : gate.confirmed ? "SHORTS_CONFIRMED" : "SHORTS_CANDIDATE";
                                            detail = match.reason;
                                            if (token != null) finishReport(token, image, null);
                                            if (gate.shouldBack(now, prefs(GuardService.this).getBoolean("blocking", false), checks.ready())) {
                                                // The only Back path. Recheck focus and mode at the point of action.
                                                if (youtubeIsActive() && prefs(GuardService.this).getBoolean("blocking", false)) {
                                                    boolean sent = performGlobalAction(GLOBAL_ACTION_BACK);
                                                    gate.backAttempted(now);
                                                    lastActionAt = System.currentTimeMillis();
                                                    lastAction = sent ? "Back sent for confirmed visual Shorts layout" : "Android declined Back";
                                                }
                                            }
                                        }
                                    });
                                } catch (final RuntimeException e) {
                                    main.post(new Runnable() {
                                        @Override public void run() { fail(number, generation, token, "Frame error: " + e.getClass().getSimpleName()); }
                                    });
                                } finally {
                                    if (small != null && small != software) small.recycle();
                                    if (software != null) software.recycle();
                                    if (hardware != null) hardware.recycle();
                                    buffer.close();
                                }
                            }
                        });
                    }
                });
            } catch (RuntimeException e) { fail(number, generation, token, "Screenshot request failed"); }
        }
    };

    private void fail(long number, long generation, String token, String why) {
        if (dead || number != requestNumber) return;
        busy = false;
        if (generation == epoch) {
            captureErrors++; consecutiveCaptureErrors++;
            lastError = why; lastErrorAt = System.currentTimeMillis();
            retryAt = SystemClock.uptimeMillis() + Math.min(4000, 800L << Math.min(3, consecutiveCaptureErrors - 1));
            invalidate("ERROR", why + "; retrying automatically");
        }
        if (token != null) finishReport(token, null, why);
        scheduleNextCapture();
    }

    JSONObject status() throws Exception {
        long now = SystemClock.uptimeMillis();
        boolean active = youtubeIsActive(), fresh = active && gate.fresh(now);
        JSONObject result = new JSONObject().put("appVersion", VERSION).put("serviceConnected", true)
            .put("youtubeVersion", identity).put("mode", prefs(this).getBoolean("blocking", false) ? "block" : "observe");
        JSONObject observation = new JSONObject().put("state", !active ? "NOT_YOUTUBE" : !fresh && latest != null ? "STALE" : state)
            .put("reason", detail).put("fresh", fresh).put("ageMs", gate.lastFrame < 0 ? -1 : now - gate.lastFrame)
            .put("positiveFrames", gate.positives).put("negativeFrames", gate.negatives);
        if (fresh && latest != null) observation.put("matched", latest.matched).put("scores", new org.json.JSONArray(latest.scores))
            .put("layout", latest.layout).put("background", latest.background).put("icons", latest.icons).put("strong", latest.strong);
        result.put("current", observation).put("checks", new JSONObject().put("short", checks.shorts)
            .put("normal", checks.normal).put("ad", checks.ad).put("ready", checks.ready()));
        result.put("lastAction", new JSONObject().put("description", lastAction).put("atUnixMs", lastActionAt));
        result.put("timing", new JSONObject().put("pollMs", captureInterval)
            .put("detectionMs", detectionMs).put("backAttempts", gate.backAttempts)
            .put("captureErrors", captureErrors).put("consecutiveCaptureErrors", consecutiveCaptureErrors)
            .put("lastError", lastError).put("lastErrorAtUnixMs", lastErrorAt));
        result.put("spokenServices", spokenServices());
        return result;
    }

    private org.json.JSONArray spokenServices() {
        org.json.JSONArray services = new org.json.JSONArray();
        AccessibilityManager manager = (AccessibilityManager)getSystemService(ACCESSIBILITY_SERVICE);
        if (manager == null) return services;
        try {
            for (AccessibilityServiceInfo info : manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_SPOKEN)) {
                services.put(new JSONObject().put("component", info.getId())
                    .put("label", info.getResolveInfo().loadLabel(getPackageManager()).toString()));
            }
        } catch (Exception ignored) { }
        return services;
    }

    JSONObject mode(boolean blocking) throws Exception {
        String version = youtubeVersion();
        if (!version.equals(identity)) { clearChecks(version); invalidate("WAITING", "YouTube changed; repeat setup checks"); }
        if (blocking && !checks.ready()) throw new IllegalStateException("Complete short, normal and ad setup checks first");
        prefs(this).edit().putBoolean("blocking", blocking).apply();
        invalidate("WAITING", blocking ? "Blocking enabled; waiting for a fresh Shorts match" : "Observation mode; no Back actions");
        return status();
    }

    JSONObject check(String label) throws Exception {
        prefs(this).edit().putBoolean("blocking", false).apply();
        if (!youtubeIsActive()) throw new IllegalStateException("Keep the labeled YouTube screen visible while running the check");
        boolean pass = checks.record(label, gate, SystemClock.uptimeMillis());
        prefs(this).edit().putBoolean("checkShort", checks.shorts).putBoolean("checkNormal", checks.normal)
            .putBoolean("checkAd", checks.ad).apply();
        return new JSONObject().put("label", label).put("passed", pass).put("status", status());
    }

    void report(String token) throws Exception {
        if (token == null || !token.matches("[a-f0-9]{32}")) throw new IllegalArgumentException("Invalid report token");
        if (!youtubeIsActive()) throw new IllegalStateException("Open the YouTube screen to report first");
        if (reportToken != null) throw new IllegalStateException("Another report is pending");
        prefs(this).edit().putBoolean("blocking", false).apply();
        deleteFile("report.png"); deleteFile("report.json");
        reportToken = token;
    }

    private void finishReport(String token, byte[] image, String error) {
        if (!token.equals(reportToken)) return;
        try {
            JSONObject data = status().put("requestId", token).put("createdAtUnixMs", System.currentTimeMillis());
            if (error != null) data.put("error", error);
            if (image != null) write("report.png", image);
            write("report.json", data.toString(2).getBytes(StandardCharsets.UTF_8));
        } catch (Exception ignored) { state = "ERROR"; detail = "Could not write the requested report"; }
        finally { reportToken = null; }
    }

    private void write(String name, byte[] bytes) throws Exception {
        File temporary = new File(getFilesDir(), name + ".tmp");
        try (FileOutputStream out = new FileOutputStream(temporary)) { out.write(bytes); }
        if (!temporary.renameTo(new File(getFilesDir(), name))) throw new IllegalStateException("Could not save " + name);
    }

    @Override public void onInterrupt() { invalidate("WAITING", "Waiting after accessibility interruption"); }
    @Override public void onDestroy() {
        dead = true; epoch++; main.removeCallbacksAndMessages(null); worker.shutdown();
        if (current == this) current = null;
        super.onDestroy();
    }
}
