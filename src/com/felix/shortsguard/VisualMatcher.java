package com.felix.shortsguard;

import java.util.Locale;

/** Small, dependency-free, contrast-invariant match of a calibrated control row. */
public final class VisualMatcher {
    public static final int WIDTH = 960, HEIGHT = 540;
    private static final int SIZE = 24, N = SIZE * SIZE, RANGE = 12;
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
        public boolean icons, background, panels;
        public String reason = "No valid frame";
        public double mean, minimum;
        public double[] scores = new double[4];
        public int dx, dy;
        public int panelBands;
        public String summary() {
            return String.format(Locale.ROOT,
                "%s; %s; icons %.2f/%.2f/%.2f/%.2f; background=%s panels=%s",
                matched ? "SHORTS" : "NO_MATCH", reason, scores[0], scores[1], scores[2], scores[3], background, panels);
        }
    }

    /** Input is an ARGB frame resized to 960 x 540, with the original 16:9 aspect. */
    public Result detect(int[] argb, int width, int height) {
        Result best = new Result();
        if (width != WIDTH || height != HEIGHT || argb.length != width * height) return best;
        int[] gray = new int[argb.length];
        for (int i = 0; i < argb.length; i++) {
            int p = argb[i];
            gray[i] = (77 * ((p >> 16) & 255) + 150 * ((p >> 8) & 255) + 29 * (p & 255)) >> 8;
        }
        // Shared translation preserves the spacing and order of the four icons.
        // A little per-icon tolerance accounts for antialiasing and half pixels.
        int cacheRange = RANGE + 1, side = 2 * cacheRange + 1;
        double[][] cache = new double[4][side * side];
        for (int k = 0; k < 4; k++) {
            for (int dy = -cacheRange; dy <= cacheRange; dy++) {
                for (int dx = -cacheRange; dx <= cacheRange; dx++) {
                    cache[k][(dy + cacheRange) * side + dx + cacheRange] =
                        correlation(gray, X[k] + dx, Y + dy, weights[k]);
                }
            }
        }
        double bestQuality = -1;
        for (int dy = -RANGE; dy <= RANGE; dy++) {
            for (int dx = -RANGE; dx <= RANGE; dx++) {
                double[] scores = new double[4];
                double min = 1, mean = 0;
                for (int k = 0; k < 4; k++) {
                    double score = 0;
                    for (int ly = -1; ly <= 1; ly++) for (int lx = -1; lx <= 1; lx++) {
                        score = Math.max(score, cache[k][(dy + ly + cacheRange) * side + dx + lx + cacheRange]);
                    }
                    scores[k] = score; min = Math.min(min, score); mean += score / 4;
                }
                double quality = min * .65 + mean * .35;
                if (quality > bestQuality) {
                    bestQuality = quality; best.minimum = min; best.mean = mean;
                    best.scores = scores; best.dx = dx; best.dy = dy;
                }
            }
        }
        best.icons = best.minimum >= .90 && best.mean >= .94;
        int bg = argb[100 * WIDTH + 120];
        best.background = uniform(argb, 40, 40, 260, 500, bg) >= .94
            && uniform(argb, 640 + best.dx, 30 + best.dy, 925 + best.dx, 225 + best.dy, bg) >= .94;
        // Titles wrap, channel names vary, and focused cards change color.
        // Look for two broad cards separated by an actual background gap,
        // instead of assuming that two tiny fixed rectangles have one color.
        best.panelBands = panelBands(argb, bg, best.dx, best.dy);
        best.panels = best.panelBands >= 2;
        best.matched = best.icons && best.background && best.panels;
        best.reason = !best.icons ? "Four control icons not confirmed"
            : !best.background ? "Shorts background layout not confirmed"
            : !best.panels ? "Two Shorts side-panel bands not confirmed" : "Control row and side layout confirmed";
        return best;
    }

    private static int panelBands(int[] p, int bg, int dx, int dy) {
        int bands = 0, cardRows = 0, gapRows = 0;
        int[] row = new int[11];
        for (int y = 232; y <= 448; y += 2) {
            int background = 0;
            for (int i = 0; i < row.length; i++) {
                int x = 640 + i * 28 + dx;
                row[i] = p[(y + dy) * WIDTH + x];
                if (distance(row[i], bg) <= 12) background++;
            }
            boolean card = false;
            for (int color : row) {
                if (distance(color, bg) < 10 || distance(row[0], color) > 12 || distance(row[10], color) > 12) continue;
                int matching = 0;
                for (int v : row) if (distance(v, color) <= 12) matching++;
                if (matching >= 8) { card = true; break; }
            }
            if (card) { cardRows++; gapRows = 0; }
            else if (background == row.length) {
                if (++gapRows >= 2) {
                    if (cardRows >= 6) bands++;
                    cardRows = 0;
                }
            } else gapRows = 0;
        }
        if (cardRows >= 6) bands++;
        return bands;
    }

    private static int distance(int a, int b) {
        return Math.max(Math.abs(((a >> 16) & 255) - ((b >> 16) & 255)),
            Math.max(Math.abs(((a >> 8) & 255) - ((b >> 8) & 255)), Math.abs((a & 255) - (b & 255))));
    }

    private static double uniform(int[] p, int left, int top, int right, int bottom, int reference) {
        int good = 0, total = 0;
        for (int y = top; y < bottom; y += 8) for (int x = left; x < right; x += 8) {
            if (x < 0 || x >= WIDTH || y < 0 || y >= HEIGHT) return 0;
            if (distance(p[y * WIDTH + x], reference) <= 12) good++;
            total++;
        }
        return total == 0 ? 0 : (double) good / total;
    }

    private double correlation(int[] gray, int x, int y, double[] template) {
        double sum = 0, squares = 0, dot = 0;
        for (int r = 0, i = 0; r < SIZE; r++) {
            int offset = (y + r) * WIDTH + x;
            for (int c = 0; c < SIZE; c++, i++) {
                int v = gray[offset + c]; sum += v; squares += v * v;
                dot += template[i] * v;
            }
        }
        double variance = squares - sum * sum / N;
        if (variance < N * 8 * 8) return 0;
        // Focus changes an icon from white-on-dark to dark-on-white.
        return Math.min(1, Math.abs(dot) / Math.sqrt(variance));
    }
}
