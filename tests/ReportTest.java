import com.felix.shortsguard.FrameGate;
import com.felix.shortsguard.VisualMatcher;
import java.io.File;

/** Private reports remain external: four Shorts PNGs, a normal ad, a normal video. */
public final class ReportTest {
    public static void main(String[] args) throws Exception {
        if (args.length != 6) throw new IllegalArgumentException("Expected four Shorts, commercial and video PNG paths");
        for (int i = 0; i < args.length; i++) {
            VisualMatcher.Result result = VisualTest.detect(VisualTest.load(args[i]));
            System.out.println(new File(args[i]).getParentFile().getName() + ": " + result.summary());
            VisualTest.check("labeled report " + args[i], result.matched == (i < 4));
            if (i == 2) {
                VisualTest.check("sponsored Short uses separate layout", "shorts-ad".equals(result.layout));
                VisualTest.check("sponsored Short requires multiple frames", !result.strong);
                FrameGate gate = new FrameGate();
                gate.frame(result.matched, result.strong, 10000, 10050);
                VisualTest.check("sponsored Short waits for second frame", !gate.shouldBack(10050, true, true));
                gate.frame(result.matched, result.strong, 10500, 10550);
                VisualTest.check("sponsored Short can exit after confirmation", gate.shouldBack(10550, true, true));
            }
        }
        System.out.println("Six real report classifications and sponsored Short confirmation passed");
    }
}
