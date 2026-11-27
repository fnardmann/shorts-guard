package com.felix.shortsguard;

/** Manual labels verify live positive and negative examples before activation. */
public final class SetupChecks {
    public boolean shorts, normal, ad;
    public boolean ready() { return shorts && normal && ad; }
    public void reset() { shorts = normal = ad = false; }
    public boolean record(String label, FrameGate gate, long now) {
        boolean pass;
        if ("short".equals(label)) { pass = gate.fresh(now) && gate.confirmed; shorts = pass; }
        else if ("normal".equals(label)) { pass = gate.fresh(now) && gate.negatives >= 3; normal = pass; }
        else if ("ad".equals(label)) { pass = gate.fresh(now) && gate.negatives >= 3; ad = pass; }
        else throw new IllegalArgumentException("Check must be short, normal or ad");
        return pass;
    }
}
