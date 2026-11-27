import com.felix.shortsguard.FrameGate;
import com.felix.shortsguard.SetupChecks;

public final class LogicTest {
    private static int count;
    static void check(String name, boolean pass) { count++; if (!pass) throw new AssertionError(name); }
    static FrameGate frames(boolean match, long start) {
        FrameGate g = new FrameGate();
        g.frame(match, start, start + 50); g.frame(match, start + 1000, start + 1050); g.frame(match, start + 2000, start + 2050);
        return g;
    }
    public static void main(String[] args) {
        FrameGate g = new FrameGate();
        check("first frame accepted", g.frame(true, 10000, 10050));
        check("single hit never blocks", !g.shouldBack(10050, true, true));
        g.frame(true, 11000, 11050);
        check("two hits never block", !g.shouldBack(11050, true, true));
        g.frame(true, 12000, 12050);
        check("three fresh hits confirm", g.confirmed);
        check("observation never sends Back", !g.shouldBack(12050, false, true));
        check("checks are mandatory", !g.shouldBack(12050, true, false));
        check("confirmed and validated can block", g.shouldBack(12050, true, true));
        g.didBack(12050); g.frame(true, 13000, 13050);
        check("one Back per encounter", !g.shouldBack(13050, true, true));
        g.frame(true, 18000, 18050); g.frame(true, 19000, 19050); g.frame(true, 20000, 20050);
        check("sustained match stays latched", !g.shouldBack(20050, true, true));
        g.frame(false, 21000, 21050); g.frame(false, 22000, 22050);
        check("two negatives do not rearm", g.latched);
        g.frame(false, 23000, 23050);
        check("three negatives rearm", !g.latched);
        g.frame(true, 24000, 24050); g.frame(true, 25000, 25050); g.frame(true, 26000, 26050);
        check("new confirmed encounter can block", g.shouldBack(26050, true, true));
        check("stale results cannot block", !g.shouldBack(30000, true, true));
        check("future timestamps rejected", !g.frame(true, 40000, 39000));
        g = frames(true, 10000);
        check("duplicate rejected", !g.frame(true, 12000, 12010));
        check("duplicates erase confirmation", !g.confirmed);
        g = frames(true, 10000); g.reset();
        check("focus/mode reset clears match", !g.confirmed && !g.fresh(12050));
        g.frame(true, 15000, 15050);
        check("fresh encounter needs confirmation again", !g.shouldBack(15050, true, true));
        g = new FrameGate();
        g.frame(true, 10000, 10001);g.frame(true, 10200, 10201);g.frame(true, 10400, 10401);
        check("fast callbacks are not three stable frames", !g.confirmed);
        g = frames(true, 10000);g.frame(true, 16000, 16050);
        check("gap resets streak", !g.confirmed);
        g = new FrameGate();
        check("old capture rejected", !g.frame(true, 10000, 13000));
        SetupChecks checks = new SetupChecks();
        check("no checks initially", !checks.ready());
        check("Short check requires positive", !checks.record("short", frames(false, 10000), 12050));
        check("normal rejects confirmed Shorts", !checks.record("normal", frames(true, 10000), 12050));
        check("ad rejects confirmed Shorts", !checks.record("ad", frames(true, 10000), 12050));
        check("positive Short check", checks.record("short", frames(true, 10000), 12050));
        check("negative normal check", checks.record("normal", frames(false, 10000), 12050));
        check("ad check is still required", !checks.ready());
        check("negative ad check", checks.record("ad", frames(false, 10000), 12050));
        check("all checks ready", checks.ready());
        check("stale check rejected", !checks.record("normal", frames(false, 10000), 17000));
        check("failed recheck revokes readiness", !checks.ready());
        checks.reset();check("version/reset revokes all checks", !checks.shorts && !checks.normal && !checks.ad);
        System.out.println(count + " state-machine and setup checks passed");
    }
}
