package com.felix.shortsguard;

/** Main-thread state machine. Every Back decision uses only current, fresh frames. */
public final class FrameGate {
    public static final long POLL_INTERVAL = 400, MAX_AGE = 1500, BACK_INTERVAL = 1200;
    public static final int MAX_BACK_ATTEMPTS = 3;
    public int positives, negatives, backAttempts;
    public boolean confirmed;
    public long lastFrame = -1;
    private long firstPositive = -1, lastBack = -10000;

    public void reset() {
        positives = negatives = backAttempts = 0; confirmed = false;
        lastFrame = firstPositive = -1;
        // Keep the action interval across focus/mode changes.
    }

    public boolean fresh(long now) { return lastFrame >= 0 && now >= lastFrame && now - lastFrame <= MAX_AGE; }

    public boolean frame(boolean matched, long captured, long now) {
        return frame(matched, false, captured, now);
    }

    public boolean frame(boolean matched, boolean strong, long captured, long now) {
        if (captured < 0 || captured > now || now - captured > MAX_AGE
            || (lastFrame >= 0 && captured <= lastFrame)) {
            positives = negatives = 0; confirmed = false; firstPositive = -1;
            return false;
        }
        if (lastFrame >= 0 && (captured - lastFrame < 300 || captured - lastFrame > 2000)) {
            positives = negatives = 0; firstPositive = -1;
        }
        lastFrame = captured;
        if (matched) {
            negatives = 0;
            if (positives++ == 0) firstPositive = captured;
            confirmed = strong || (positives >= 2 && captured - firstPositive >= 300);
        } else {
            positives = 0; firstPositive = -1; confirmed = false;
            negatives++;
            // A fresh nonmatching frame proves the previous viewer has gone.
            backAttempts = 0;
        }
        return true;
    }

    public boolean shouldBack(long now, boolean blocking, boolean checksPassed) {
        // Android accepting Back does not prove YouTube actually left the viewer.
        // Retry only on a newly confirmed, still-visible Short, at most three times.
        return fresh(now) && confirmed && blocking && checksPassed
            && backAttempts < MAX_BACK_ATTEMPTS && now - lastBack >= BACK_INTERVAL;
    }

    public void backAttempted(long now) {
        lastBack = now; backAttempts++;
        // A retry must be supported by a new frame, never this same result.
        positives = 0; firstPositive = -1; confirmed = false;
    }
}
