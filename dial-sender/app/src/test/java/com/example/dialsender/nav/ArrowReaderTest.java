package com.example.dialsender.nav;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Arrows drawn here, not Google's: chevron and filled heads, several strokes, sizes and backgrounds. */
public class ArrowReaderTest {
    private static final int WHITE = 0xFFFFFFFF, GREY = 0x60FFFFFF;

    /** A 24-unit drawing, like a Material icon. */
    private static final class Pic {
        final int size;
        final int[] px;

        Pic(int size, int back) {
            this.size = size;
            px = new int[size * size];
            java.util.Arrays.fill(px, back);
        }

        Pic line(double stroke, int color, double... p) {
            for (int i = 0; i + 3 < p.length; i += 2)
                for (int y = 0; y < size; y++)
                    for (int x = 0; x < size; x++)
                        if (toSegment((x + .5) * 24 / size, (y + .5) * 24 / size, p[i], p[i + 1], p[i + 2], p[i + 3]) <= stroke / 2)
                            px[y * size + x] = color;
            return this;
        }

        /** A head with its tip at (x, y), pointing {@code deg} clockwise from up. */
        Pic head(boolean filled, double stroke, double len, double x, double y, double deg) {
            double a = Math.toRadians(deg), dx = Math.sin(a), dy = -Math.cos(a);
            double bx = x - dx * len, by = y - dy * len;
            for (double k = filled ? 0 : 1; k <= 1; k += 0.05) {
                line(filled ? 0.6 : stroke, WHITE, x, y, bx - dy * len * k, by + dx * len * k);
                line(filled ? 0.6 : stroke, WHITE, x, y, bx + dy * len * k, by - dx * len * k);
            }
            return this;
        }

        Turn read() {
            return ArrowReader.read(px, size, size);
        }
    }

    private static double toSegment(double x, double y, double ax, double ay, double bx, double by) {
        double l = (bx - ax) * (bx - ax) + (by - ay) * (by - ay);
        double t = l == 0 ? 0 : Math.max(0, Math.min(1, ((x - ax) * (bx - ax) + (y - ay) * (by - ay)) / l));
        return Math.hypot(x - ax - t * (bx - ax), y - ay - t * (by - ay));
    }

    static int[] rightArrow(int size) {
        return new Pic(size, 0).line(2, WHITE, 6, 21, 6, 10, 18, 10).head(false, 2, 5, 20, 10, 90).px;
    }

    private interface Draw {
        Pic on(Pic p, boolean filled, double stroke);
    }

    private static void all(Turn want, Draw d) {
        for (int size : new int[] { 48, 96, 168, 256 })
            for (boolean filled : new boolean[] { false, true })
                for (double stroke : new double[] { 1.8, 2.6 })
                    for (int back : new int[] { 0, 0xFF0F6B4F }) // transparent; Maps' green card
                        assertEquals(want + " size " + size + " filled " + filled + " stroke " + stroke + " back " + back,
                                want, d.on(new Pic(size, back), filled, stroke).read());
    }

    @Test
    public void turns() {
        all(Turn.RIGHT, (p, f, s) -> p.line(s, WHITE, 6, 21, 6, 10, 18, 10).head(f, s, 5, 20, 10, 90));
        all(Turn.LEFT, (p, f, s) -> p.line(s, WHITE, 18, 21, 18, 10, 6, 10).head(f, s, 5, 4, 10, -90));
    }

    @Test
    public void straightAndKeep() {
        all(Turn.STRAIGHT, (p, f, s) -> p.line(s, WHITE, 12, 22, 12, 5).head(f, s, 5, 12, 3, 0));
        all(Turn.SLIGHT_RIGHT, (p, f, s) -> p.line(s, WHITE, 7, 22, 7, 16, 14, 10, 14, 5).head(f, s, 5, 14, 3, 0));
        all(Turn.SLIGHT_LEFT, (p, f, s) -> p.line(s, WHITE, 17, 22, 17, 16, 10, 10, 10, 5).head(f, s, 5, 10, 3, 0));
    }

    @Test
    public void slight() {
        all(Turn.SLIGHT_RIGHT, (p, f, s) -> p.line(s, WHITE, 7, 22, 7, 15, 16, 6).head(f, s, 5, 17.5, 4.5, 45));
        all(Turn.SLIGHT_LEFT, (p, f, s) -> p.line(s, WHITE, 17, 22, 17, 15, 8, 6).head(f, s, 5, 6.5, 4.5, -45));
    }

    @Test
    public void uTurn() {
        all(Turn.U_TURN, (p, f, s) -> p.line(s, WHITE, 18, 21, 18, 7, 15, 4, 11, 4, 8, 7, 8, 16).head(f, s, 5, 8, 18, 180));
    }

    @Test
    public void theFaintOtherRoadIsIgnored() {
        assertEquals(Turn.RIGHT, new Pic(96, 0).line(2, GREY, 6, 10, 6, 2).line(2, WHITE, 6, 21, 6, 10, 18, 10)
                .head(false, 2, 5, 20, 10, 90).read());
    }

    @Test
    public void unclearIsNothing() {
        assertNull("blank", new Pic(96, 0).read());
        assertNull("plate", new Pic(96, 0xFF0F6B4F).read());
        assertNull("a road without an arrow", new Pic(96, 0).line(2, WHITE, 12, 22, 12, 3).read());
        assertNull("two ways", new Pic(96, 0).line(2, WHITE, 5, 12, 19, 12)
                .head(false, 2, 5, 21, 12, 90).head(false, 2, 5, 3, 12, -90).read());
        // A pin: a disc whose point is at the bottom.
        Pic pin = new Pic(96, 0);
        for (double y = 9; y < 22; y += 0.25) pin.line(0.6, WHITE, 12 - 6 * (22 - y) / 13, y, 12 + 6 * (22 - y) / 13, y);
        assertNull("pin", pin.line(12, WHITE, 12, 8, 12, 8).read());
        // The navigation needle: a tip and wings, no shaft.
        Pic needle = new Pic(96, 0);
        for (double y = 2; y < 20; y += 0.25) needle.line(0.6, WHITE, 12 - 7 * (y - 2) / 18, y, 12 + 7 * (y - 2) / 18, y);
        assertNull("needle", needle.read());
        assertNull("two equal colours", new Pic(96, 0).line(2, 0xFF505050, 6, 10, 6, 2).line(2, WHITE, 6, 21, 6, 10, 18, 10)
                .head(false, 2, 5, 20, 10, 90).read());
    }
}
