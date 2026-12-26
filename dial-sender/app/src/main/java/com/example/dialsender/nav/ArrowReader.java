package com.example.dialsender.nav;

import java.util.Arrays;

/**
 * Reads the direction of a manoeuvre arrow from its picture, by its shape: it looks for an arrowhead (a tip that
 * widens evenly on both sides and then drops to a narrower shaft) in each of the eight directions. No pictures
 * from Google Maps are stored or compared, so a restyled arrow still reads.
 *
 * <p>Anything unclear (no head, two heads, a pin, a compass needle without a shaft) is null: the watch then shows
 * text only, because a wrong arrow is worse than none.
 */
public final class ArrowReader {
    /** Working size: the drawing's longer side, in cells. */
    private static final int N = 64;

    private ArrowReader() {
    }

    /** @param argb row-major pixels, as Bitmap.getPixels gives them */
    public static Turn read(int[] argb, int w, int h) {
        if (argb == null || w < 12 || h < 12 || argb.length < w * h) return null;
        boolean[] ink = ink(argb, w, h);
        double[][] pts = cells(ink, w, h);
        if (pts == null) return null;

        int found = -1;
        for (int i = 0; i < 8; i++) {
            boolean head = headAt(pts, i * Math.PI / 4, null);
            // A U-turn's shaft usually ends lower than its head: look for a second end pointing down, beside it.
            if (!head && i == 4) head = headAt(pts, Math.PI, lowest(pts));
            if (!head) continue;
            if (found >= 0) return null; // two heads: a fork sign, or not an arrow
            found = i;
        }
        switch (found) { // counted clockwise from "up"
            case 0: return upwards(pts);
            case 1: return Turn.SLIGHT_RIGHT;
            case 2:
            case 3: return Turn.RIGHT; // 3: a sharp right, drawn pointing back down
            case 4: return Turn.U_TURN;
            case 5:
            case 6: return Turn.LEFT;
            case 7: return Turn.SLIGHT_LEFT;
            default: return null;
        }
    }

    /** Pointing up: straight on, or a "keep left/right" whose shaft starts to one side of the tip. */
    private static Turn upwards(double[][] pts) {
        double top = Double.MAX_VALUE, bottom = -Double.MAX_VALUE;
        for (double[] p : pts) {
            top = Math.min(top, p[1]);
            bottom = Math.max(bottom, p[1]);
        }
        double tip = 0, tail = 0;
        int nTip = 0, nTail = 0;
        for (double[] p : pts) {
            if (p[1] < top + 2) {
                tip += p[0];
                nTip++;
            }
            if (p[1] > bottom - 2) {
                tail += p[0];
                nTail++;
            }
        }
        double shift = tip / nTip - tail / nTail;
        if (shift > N * 0.15) return Turn.SLIGHT_RIGHT;
        if (shift < -N * 0.15) return Turn.SLIGHT_LEFT;
        return Turn.STRAIGHT;
    }

    /** Which pixels belong to the arrow: strongly drawn ones, on a transparent or a plain background. */
    private static boolean[] ink(int[] argb, int w, int h) {
        int n = w * h;
        int[] alpha = new int[n];
        int maxAlpha = 0, opaque = 0;
        for (int i = 0; i < n; i++) {
            alpha[i] = argb[i] >>> 24;
            maxAlpha = Math.max(maxAlpha, alpha[i]);
            if (alpha[i] > 128) opaque++;
        }
        boolean[] ink = new boolean[n];
        if (maxAlpha < 40) return ink;

        // Mostly filled: a coloured square or disc behind the arrow. The arrow is what differs from its colour.
        boolean plate = opaque > n * 0.5;
        int back = plate ? commonest(argb) : 0;
        double[] strength = new double[n];
        double max = 0;
        for (int i = 0; i < n; i++) {
            if (plate) strength[i] = alpha[i] > 128 ? distance(argb[i], back) : 0;
            else strength[i] = alpha[i];
            max = Math.max(max, strength[i]);
        }
        if (plate && max < 60) return ink; // no contrast
        for (int i = 0; i < n; i++) ink[i] = strength[i] > max * 0.6; // leaves out the faint "other road"

        if (!plate) {
            // Two colours drawn equally strong: no way to tell the turn from the other road, so nothing is read.
            int main = commonest(argb), inked = 0, other = 0;
            for (int i = 0; i < n; i++) {
                if (!ink[i]) continue;
                inked++;
                if (distance(argb[i], main) > 90) other++;
            }
            if (other > inked * 0.05) return new boolean[n];
        }
        return ink;
    }

    private static int commonest(int[] argb) {
        int[] count = new int[4096];
        int best = 0;
        for (int p : argb) {
            if ((p >>> 24) <= 128) continue;
            int k = ((p >> 12) & 0xF00) | ((p >> 8) & 0xF0) | ((p >> 4) & 0xF);
            if (++count[k] > count[best]) best = k;
        }
        int r = (best >> 8) & 0xF, g = (best >> 4) & 0xF, b = best & 0xF;
        return 0xFF000000 | (r * 17) << 16 | (g * 17) << 8 | b * 17;
    }

    private static double distance(int a, int b) {
        int r = ((a >> 16) & 255) - ((b >> 16) & 255), g = ((a >> 8) & 255) - ((b >> 8) & 255), c = (a & 255) - (b & 255);
        return Math.sqrt(r * r + g * g + c * c);
    }

    /** The drawing cropped and scaled so its longer side is N cells: the centres (x, y) of the inked ones. */
    private static double[][] cells(boolean[] ink, int w, int h) {
        int x0 = w, y0 = h, x1 = -1, y1 = -1;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++)
                if (ink[y * w + x]) {
                    x0 = Math.min(x0, x);
                    x1 = Math.max(x1, x);
                    y0 = Math.min(y0, y);
                    y1 = Math.max(y1, y);
                }
        int side = Math.max(x1 - x0, y1 - y0) + 1;
        if (x1 < 0 || side < 10) return null;
        double[][] out = new double[N * N][];
        int n = 0;
        for (int cy = 0; cy < N; cy++)
            for (int cx = 0; cx < N; cx++) {
                int x = x0 + (int) ((cx + 0.5) * side / N), y = y0 + (int) ((cy + 0.5) * side / N);
                if (x <= x1 && y <= y1 && ink[y * w + x]) out[n++] = new double[] { cx, cy };
            }
        return n < 60 ? null : Arrays.copyOf(out, n);
    }

    /** The column where the drawing ends at the bottom. */
    private static Double lowest(double[][] pts) {
        double[] low = pts[0];
        for (double[] p : pts) if (p[1] > low[1]) low = p;
        return low[0];
    }

    /**
     * Whether an arrowhead points along {@code angle} (clockwise from up) at the drawing's far end that way.
     *
     * @param skip a column whose surroundings are left out, or null
     */
    private static boolean headAt(double[][] all, double angle, Double skip) {
        double[][] pts = all;
        if (skip != null) {
            pts = new double[all.length][];
            int kept = 0;
            for (double[] p : all) if (Math.abs(p[0] - skip) > N * 0.18) pts[kept++] = p;
            if (kept < 60) return false;
            pts = Arrays.copyOf(pts, kept);
        }
        double dx = Math.sin(angle), dy = -Math.cos(angle);
        double far = -Double.MAX_VALUE;
        for (double[] p : pts) far = Math.max(far, p[0] * dx + p[1] * dy);
        double axis = 0;
        int n = 0;
        for (double[] p : pts)
            if (p[0] * dx + p[1] * dy > far - 1.5) {
                axis += p[1] * dx - p[0] * dy;
                n++;
            }
        axis /= n;

        // For each depth behind the tip: how far the ink reaches to either side, and how much is off the axis.
        double[] left = new double[N * 2], right = new double[N * 2];
        for (double[] p : pts) {
            int t = (int) (far - (p[0] * dx + p[1] * dy));
            double side = p[1] * dx - p[0] * dy - axis;
            left[t] = Math.max(left[t], -side);
            right[t] = Math.max(right[t], side);
        }
        if (Math.max(left[0], right[0]) > 6) return false; // a flat end, not a tip

        // The head ends where it stops widening.
        int end = 0;
        double wide = Math.min(left[0], right[0]);
        for (int t = 1; t < N * 0.6; t++) {
            double both = Math.min(left[t], right[t]);
            if (Math.abs(left[t] - right[t]) > 3 + 0.2 * both) break;
            if (both > wide) {
                wide = both;
                end = t;
            } else if (t > end + 3) break;
        }
        if (wide < 8 || end < 5) return false;
        double slope = wide / end;
        if (slope < 0.5 || slope > 2.2) return false;

        // Behind it, the ink must be clearly narrower than the head (the shaft may already bend away).
        int behind = end + Math.max(4, (int) (wide * 0.6));
        int shaft = 0;
        double from = Double.MAX_VALUE, to = -Double.MAX_VALUE;
        for (double[] p : pts) {
            double t = far - (p[0] * dx + p[1] * dy);
            if (t < behind || t >= behind + 3) continue;
            double side = p[1] * dx - p[0] * dy - axis;
            if (Math.abs(side) <= wide * 1.1) {
                from = Math.min(from, side);
                to = Math.max(to, side);
            }
            if (Math.abs(side) < wide * 0.35) shaft++;
        }
        return shaft >= 6 && to - from < wide * 1.35;
    }
}
