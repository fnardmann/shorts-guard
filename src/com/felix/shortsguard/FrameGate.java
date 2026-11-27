package com.felix.shortsguard;

/** Main-thread state machine. Every Back decision uses only current, fresh frames. */
public final class FrameGate {
    public static final long MAX_AGE = 1500;
    public int positives, negatives;
    public boolean confirmed, latched;
    public long lastFrame = -1;
    private long firstPositive = -1, lastBack = -10000;

    public void reset() {
        positives = negatives = 0; confirmed = latched = false;
        lastFrame = firstPositive = -1;
    }

    public boolean fresh(long now) { return lastFrame >= 0 && now >= lastFrame && now - lastFrame <= MAX_AGE; }

    public boolean frame(boolean matched, long captured, long now) {
        if (captured < 0 || captured > now || now - captured > MAX_AGE
            || (lastFrame >= 0 && captured <= lastFrame)) {
            positives = negatives = 0; confirmed = false; firstPositive = -1;
            return false;
        }
        if (lastFrame >= 0 && (captured - lastFrame < 500 || captured - lastFrame > 2000)) {
            positives = negatives = 0; firstPositive = -1;
        }
        lastFrame = captured;
        if (matched) {
            negatives = 0;
            if (positives++ == 0) firstPositive = captured;
            confirmed = positives >= 3 && captured - firstPositive >= 1500;
        } else {
            positives = 0; firstPositive = -1; confirmed = false;
            if (++negatives >= 3) latched = false;
        }
        return true;
    }

    public boolean shouldBack(long now, boolean blocking, boolean checksPassed) {
        return fresh(now) && confirmed && blocking && checksPassed && !latched && now - lastBack >= 5000;
    }

    public void didBack(long now) { lastBack = now; latched = true; }
}
