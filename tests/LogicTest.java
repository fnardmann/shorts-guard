import com.felix.shortsguard.FrameGate;
import com.felix.shortsguard.SetupChecks;

public final class LogicTest {
    private static int count;
    static void check(String name, boolean pass) { count++; if (!pass) throw new AssertionError(name); }
    static FrameGate frames(boolean match, long start) {
        FrameGate g = new FrameGate();
        g.frame(match, start, start + 50); g.frame(match, start + 400, start + 450); g.frame(match, start + 800, start + 850);
        return g;
    }
    public static void main(String[] args) {
        FrameGate g = new FrameGate();
        check("first ordinary frame accepted", g.frame(true, 10000, 10050));
        check("ordinary single hit waits", !g.shouldBack(10050, true, true));
        g.frame(true, 10400, 10450);
        check("two ordinary frames confirm in 400ms", g.confirmed && g.shouldBack(10450, true, true));
        check("observation never sends Back", !g.shouldBack(10450, false, true));
        check("setup checks are mandatory", !g.shouldBack(10450, true, false));
        g = new FrameGate();
        g.frame(true, true, 10000, 10050);
        check("near-exact match acts on first fresh frame", g.shouldBack(10050, true, true));
        g.backAttempted(10050);
        check("same result cannot send another Back", !g.shouldBack(11250, true, true));
        g.frame(true, true, 10400, 10450);
        check("no action burst while Back settles", !g.shouldBack(10450, true, true));
        g.frame(true, true, 11200, 11250);
        check("still-visible Short can retry", g.shouldBack(11250, true, true));
        g.backAttempted(11250);
        g.frame(true, true, 12400, 12450);
        check("third attempt allowed on newly confirmed image", g.shouldBack(12450, true, true));
        g.backAttempted(12450);
        g.frame(true, true, 14000, 14050);
        check("attempt limit stops endless Back on sustained match", !g.shouldBack(14050, true, true));
        g.frame(false, 14400, 14450);
        check("leaving viewer rearms", g.backAttempts == 0);
        g.frame(true, true, 14800, 14850);
        check("quickly reopened Short is blocked without five-second wait", g.shouldBack(14850, true, true));
        check("stale results cannot block", !g.shouldBack(17000, true, true));
        check("future timestamps rejected even for strong match", !g.frame(true, true, 40000, 39000));
        g = frames(true, 10000);
        check("duplicate rejected", !g.frame(true, true, 10800, 10850));
        check("duplicate clears confirmation", !g.confirmed);
        g = frames(true, 10000); g.backAttempted(10850); g.reset();
        check("focus/mode reset clears match", !g.confirmed && !g.fresh(10850));
        g.frame(true, true, 11200, 11250);
        check("focus reset cannot bypass Back interval", !g.shouldBack(11250, true, true));
        g = new FrameGate();
        g.frame(true, 10000, 10001);g.frame(true, 10200, 10201);g.frame(true, 10400, 10401);
        check("too-close ordinary callbacks do not confirm", !g.confirmed);
        g = frames(true, 10000);g.frame(true, 14000, 14050);
        check("gap resets ordinary streak", !g.confirmed);
        g = new FrameGate();
        check("old strong capture rejected", !g.frame(true, true, 10000, 13000));
        g.frame(false, true, 14000, 14050);
        check("strong flag cannot turn nonmatch into confirmation", !g.confirmed);
        g = frames(true,10000);g.frame(false,11200,11250);
        check("fresh nonmatch cancels pending action", !g.shouldBack(11250,true,true));
        SetupChecks checks = new SetupChecks();
        check("no checks initially", !checks.ready());
        check("Short check requires positive", !checks.record("short", frames(false, 10000), 10850));
        check("normal rejects Shorts", !checks.record("normal", frames(true, 10000), 10850));
        check("ad rejects Shorts", !checks.record("ad", frames(true, 10000), 10850));
        check("positive Short check", checks.record("short", frames(true, 10000), 10850));
        check("negative normal check", checks.record("normal", frames(false, 10000), 10850));
        check("ad check is still required", !checks.ready());
        check("negative ad check", checks.record("ad", frames(false, 10000), 10850));
        check("all checks ready", checks.ready());
        check("stale check rejected", !checks.record("normal", frames(false, 10000), 17000));
        check("failed recheck revokes readiness", !checks.ready());
        checks.reset();check("version/reset revokes all checks", !checks.shorts && !checks.normal && !checks.ad);
        System.out.println(count + " state-machine and setup checks passed");
    }
}
