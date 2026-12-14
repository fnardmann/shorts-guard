package com.felix.shortsguard;

import java.util.Arrays;
import java.util.Random;

/** Synthetic controls/layout only: no private video, account names or text. */
public final class SponsoredTest {
    private static int checks;
    private static final VisualMatcher matcher = new VisualMatcher();
    private static final int BG = 0xff302020;
    private static void check(String label, boolean ok) {
        checks++;
        if (!ok) throw new AssertionError(label);
    }
    private static void fill(int[] p, int left, int top, int right, int bottom, int color) {
        for (int y = top; y < bottom; y++) Arrays.fill(p, y * 960 + left, y * 960 + right, color);
    }
    private static void icon(int[] p, int index, int x) {
        for (int y = 0; y < 24; y++) for (int col = 0; col < 24; col++) {
            int v = VisualTemplates.PIXELS[index][y * 24 + col];
            p[(462 + y) * 960 + x + col] = 0xff000000 | v << 16 | v << 8 | v;
        }
    }
    private static int[] viewer() {
        int[] p = new int[960 * 540]; Arrays.fill(p, BG);
        fill(p, 56, 0, 604, 540, 0xffeeeeee);
        fill(p, 60, 4, 600, 536, 0xff809060);
        icon(p, 0, 640); icon(p, 3, 688);
        return p;
    }
    private static VisualMatcher.Result detect(int[] p) { return matcher.detect(p, 960, 540); }
    public static void main(String[] args) {
        int[] p = viewer();
        VisualMatcher.Result result = detect(p);
        check("separate sponsored layout", result.matched && "shorts-ad".equals(result.layout));
        check("two controls never bypass temporal confirmation", !result.strong);
        for (int x : new int[] {640, 688}) {
            p = viewer(); fill(p, x - 5, 450, x + 30, 500, BG);
            check("missing control " + x, !detect(p).matched);
        }
        p = viewer(); fill(p, 56, 0, 60, 540, BG);
        check("both video edges required", !detect(p).matched);
        p = viewer(); fill(p, 600, 0, 604, 540, BG);
        check("right video edge required", !detect(p).matched);
        p = viewer(); fill(p, 0, 0, 620, 540, BG);
        check("two controls without video layout reject", !detect(p).matched);
        p = viewer(); fill(p, 688, 450, 720, 500, BG); icon(p, 3, 784);
        check("menu at ordinary four-control position cannot substitute", !detect(p).matched);
        Random noise = new Random(14);
        for (int[] rect : new int[][] {{640,30,925,225}, {736,450,925,510}, {8,30,40,510}}) {
            p = viewer();
            for (int y=rect[1];y<rect[3];y++) for (int x=rect[0];x<rect[2];x++) p[y*960+x]=noise.nextInt();
            check("textured background rejects " + rect[0], !detect(p).matched);
        }
        p = viewer();
        for (int y=4;y<536;y++) for (int x=60;x<600;x++) p[y*960+x]=noise.nextInt();
        check("video contents are irrelevant", detect(p).matched);
        p = viewer();
        for (int i=0;i<p.length;i++) {
            int c=p[i], r=(int)(((c>>16)&255)*.8+8),g=(int)(((c>>8)&255)*.8+8),b=(int)((c&255)*.8+8);
            p[i]=0xff000000|r<<16|g<<8|b;
        }
        check("moderate brightness variation", detect(p).matched);
        p = viewer();
        for (int y=450;y<500;y++) for (int x=631;x<720;x++) p[y*960+x]^=0xffffff;
        check("control focus inversion", detect(p).matched);
        int[] shifted=new int[p.length]; Arrays.fill(shifted,BG); p=viewer();
        for(int y=0;y<532;y++)for(int x=0;x<952;x++)shifted[(y+8)*960+x+8]=p[y*960+x];
        check("shared layout translation", detect(shifted).matched);
        System.out.println(checks + " synthetic sponsored-layout checks passed");
    }
}
