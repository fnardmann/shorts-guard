package com.felix.shortsguard;

import java.util.Locale;

/** Small, dependency-free, contrast-invariant match of a calibrated control row. */
public final class VisualMatcher {
    public static final int WIDTH = 960, HEIGHT = 540;
    private static final int SIZE = 24, N = SIZE * SIZE, RANGE = 12;
    private static final int CACHE_RANGE = RANGE + 1, CACHE_SIDE = 2 * CACHE_RANGE + 1;
    private static final int PATCH = SIZE + 2 * CACHE_RANGE, STRIDE = PATCH + 1;
    private static final int[] X = {640, 688, 736, 784};
    private static final int Y = 462;
    private final double[][] weights = new double[4][N];

    public VisualMatcher() {
        for (int k = 0; k < 4; k++) {
            double mean = 0, energy = 0;
            for (int v : VisualTemplates.PIXELS[k]) mean += v;
            mean /= N;
            for (int i = 0; i < N; i++) {
                double w = VisualTemplates.PIXELS[k][i] - mean;
                weights[k][i] = w; energy += w * w;
            }
            double norm = Math.sqrt(energy);
            for (int i = 0; i < N; i++) weights[k][i] /= norm;
        }
    }

    public static final class Result {
        public boolean matched;
        public boolean icons, background, strong;
        public String layout = "none";
        public String reason = "No valid frame";
        public double mean, minimum;
        public double[] scores = new double[4];
        public int dx, dy;
        public String summary() {
            return String.format(Locale.ROOT,
                "%s; %s; layout=%s; scores=%s; background=%s",
                matched ? "SHORTS" : "NO_MATCH", reason, layout, java.util.Arrays.toString(scores), background);
        }
    }

    /** Input is an ARGB frame resized to 960 x 540, with the original 16:9 aspect. */
    public Result detect(int[] argb, int width, int height) {
        Result best = new Result();
        if (width != WIDTH || height != HEIGHT || argb.length != width * height) return best;
        // Convert only the pixels reachable by the four template searches.
        int[] gray = new int[PATCH * PATCH];
        int[] sums = new int[STRIDE * STRIDE], squares = new int[STRIDE * STRIDE];
        double[][] cache = new double[4][CACHE_SIDE * CACHE_SIDE];
        for (int k = 0; k < 4; k++) {
            loadPatch(argb, X[k] - CACHE_RANGE, Y - CACHE_RANGE, gray, sums, squares);
            for (int y = 0; y < CACHE_SIDE; y++) {
                for (int x = 0; x < CACHE_SIDE; x++) {
                    cache[k][y * CACHE_SIDE + x] = correlation(gray, sums, squares, x, y, weights[k]);
                }
            }
        }
        best = align(cache, 0, 1, 2, 3);
        best.icons = best.minimum >= .90 && best.mean >= .94;
        int bg = argb[100 * WIDTH + 120];
        best.background = uniform(argb, 40, 40, 260, 500, bg) >= .94
            && uniform(argb, 640 + best.dx, 30 + best.dy, 925 + best.dx, 225 + best.dy, bg) >= .94;
        // YouTube 7.32 also renders the Shorts viewer without any cards.
        // Four matching icons and the Shorts background are sufficient;
        // near-exact matches can act on one fresh frame; other matches need two.
        best.matched = best.icons && best.background;
        best.strong = best.matched && best.minimum >= .98 && best.mean >= .985;
        best.reason = !best.icons ? "Four control icons not confirmed"
            : !best.background ? "Shorts background layout not confirmed" : "Four control icons and Shorts background confirmed";
        if (best.matched) { best.layout = "shorts"; return best; }

        // YouTube 8.03 sponsored Shorts show only heart + menu, 48px apart.
        // Reuse the heart search; evaluate the existing menu template at its
        // alternate position. Never relax the four-control layout's thresholds.
        loadPatch(argb, X[1] - CACHE_RANGE, Y - CACHE_RANGE, gray, sums, squares);
        double[] menu = new double[CACHE_SIDE * CACHE_SIDE];
        for (int y = 0; y < CACHE_SIDE; y++) for (int x = 0; x < CACHE_SIDE; x++)
            menu[y * CACHE_SIDE + x] = correlation(gray, sums, squares, x, y, weights[3]);
        Result ad = align(new double[][] {cache[0], menu}, 0, 1);
        ad.icons = ad.minimum >= .94 && ad.mean >= .97;
        int adBg = argb[100 * WIDTH + 20];
        ad.background = uniform(argb, 8, 30, 40, 510, adBg, 24) >= .94
            && uniform(argb, 640 + ad.dx, 30 + ad.dy, 925 + ad.dx, 225 + ad.dy, adBg, 24) >= .94
            && uniform(argb, 736 + ad.dx, 450 + ad.dy, 925 + ad.dx, 510 + ad.dy, adBg, 24) >= .94
            && sponsoredFrame(argb, ad.dx, ad.dy, adBg);
        ad.matched = ad.icons && ad.background;
        // Two icons provide less evidence: always require two fresh frames.
        ad.strong = false;
        ad.layout = ad.matched ? "shorts-ad" : "none";
        ad.reason = "Heart, menu and framed sponsored Shorts layout confirmed";
        return ad.matched ? ad : best;
    }

    private static Result align(double[][] cache, int... indices) {
        Result best = new Result();
        best.scores = new double[indices.length];
        // All controls must share a translation; individual jitter is at most one pixel.
        // A little per-icon tolerance accounts for antialiasing and half pixels.
        double[] scores = new double[indices.length];
        double bestQuality = -1;
        for (int dy = -RANGE; dy <= RANGE; dy++) {
            for (int dx = -RANGE; dx <= RANGE; dx++) {
                double min = 1, mean = 0;
                for (int k = 0; k < indices.length; k++) {
                    double score = 0;
                    for (int ly = -1; ly <= 1; ly++) for (int lx = -1; lx <= 1; lx++) {
                        score = Math.max(score, cache[indices[k]][(dy + ly + CACHE_RANGE) * CACHE_SIDE + dx + lx + CACHE_RANGE]);
                    }
                    scores[k] = score; min = Math.min(min, score); mean += score / indices.length;
                }
                double quality = min * .65 + mean * .35;
                if (quality > bestQuality) {
                    bestQuality = quality; best.minimum = min; best.mean = mean;
                    System.arraycopy(scores, 0, best.scores, 0, scores.length);
                    best.dx = dx; best.dy = dy;
                }
            }
        }
        return best;
    }

    private static boolean sponsoredFrame(int[] p, int dx, int dy, int bg) {
        // The wider, full-height video has two continuous light frame edges.
        // This rejects heart/menu controls pasted onto an ordinary video/ad.
        int reference = p[(270 + dy) * WIDTH + 57 + dx];
        int darkest = Math.min((reference >> 16) & 255,
            Math.min((reference >> 8) & 255, reference & 255));
        return darkest >= 100 && distance(reference, bg) >= 32
            && uniform(p, 57 + dx, 30 + dy, 60 + dx, 510 + dy, reference) >= .94
            && uniform(p, 601 + dx, 30 + dy, 604 + dx, 510 + dy, reference) >= .94;
    }

    private static int distance(int a, int b) {
        return Math.max(Math.abs(((a >> 16) & 255) - ((b >> 16) & 255)),
            Math.max(Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)), Math.abs((a & 255) - (b & 255))));
    }

    private static double uniform(int[] p, int left, int top, int right, int bottom, int reference) {
        return uniform(p, left, top, right, bottom, reference, 12);
    }

    private static double uniform(int[] p, int left, int top, int right, int bottom, int reference, int tolerance) {
        int good = 0, total = 0;
        for (int y = top; y < bottom; y += 8) for (int x = left; x < right; x += 8) {
            if (x < 0 || x >= WIDTH || y < 0 || y >= HEIGHT) return 0;
            if (distance(p[y * WIDTH + x], reference) <= tolerance) good++;
            total++;
        }
        return total == 0 ? 0 : (double) good / total;
    }

    private static void loadPatch(int[] argb, int left, int top, int[] gray, int[] sums, int[] squares) {
        // Summed-area tables give each candidate's variance with four lookups.
        // The zero border stays untouched when the arrays are reused for the next icon.
        for (int y = 0; y < PATCH; y++) {
            int rowSum = 0, rowSquares = 0;
            for (int x = 0; x < PATCH; x++) {
                int p = argb[(top + y) * WIDTH + left + x];
                int v = (77 * ((p >> 16) & 255) + 150 * ((p >> 8) & 255) + 29 * (p & 255)) >> 8;
                gray[y * PATCH + x] = v;
                rowSum += v;
                rowSquares += v * v;
                int i = (y + 1) * STRIDE + x + 1;
                sums[i] = sums[i - STRIDE] + rowSum;
                squares[i] = squares[i - STRIDE] + rowSquares;
            }
        }
    }

    private static int windowSum(int[] table, int x, int y) {
        int top = y * STRIDE + x, bottom = top + SIZE * STRIDE;
        return table[bottom + SIZE] - table[bottom] - table[top + SIZE] + table[top];
    }

    private static double correlation(int[] gray, int[] sums, int[] squares, int x, int y, double[] template) {
        double sum = windowSum(sums, x, y);
        double variance = windowSum(squares, x, y) - sum * sum / N;
        if (variance < N * 8 * 8) return 0;
        double dot = 0;
        for (int r = 0, i = 0; r < SIZE; r++) {
            int offset = (y + r) * PATCH + x;
            for (int c = 0; c < SIZE; c++, i++) {
                dot += template[i] * gray[offset + c];
            }
        }
        // Focus changes an icon from white-on-dark to dark-on-white.
        return Math.min(1, Math.abs(dot) / Math.sqrt(variance));
    }
}
