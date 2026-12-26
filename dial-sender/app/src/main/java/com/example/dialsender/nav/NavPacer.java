package com.example.dialsender.nav;

/**
 * Decides which Maps updates reach the watch. Maps reposts about once a second and the watch vibrates for every
 * notification, so only a new turn, or coming within 500, 200 and 50 m of it, gets through.
 */
public final class NavPacer {
    private static final double[] NEAR = { 500, 200, 50 };
    /** Two buzzes are never closer than this; a later update repeats what was held back. */
    static final long GAP_MS = 4000;
    /** Silence this long means the trip ended. */
    static final long TRIP_MS = 10 * 60 * 1000;

    private MapsCard sent;
    private int sentStage;
    private double closest;
    private long sentAt, seenAt;

    /** True when this card should be sent now; it then counts as sent. */
    public synchronized boolean offer(MapsCard c, long now) {
        if (sent != null && now - seenAt > TRIP_MS) reset();
        seenAt = now;
        if (sent != null && now - sentAt < GAP_MS) return false;
        if (sent != null && c.empty()) return false; // "Rerouting…" between two turns

        int stage = stage(c.metres);
        boolean fresh = sent == null
                || !c.road.equals(sent.road)
                || c.arriving && !sent.arriving
                || c.turn != null && c.turn != sent.turn
                || c.metres >= 0 && closest >= 0 && c.metres > closest + Math.max(100, closest * 0.5);
        boolean nearer = c.metres >= 0 && stage > sentStage;
        if (c.metres >= 0 && (fresh || closest < 0 || c.metres < closest)) closest = c.metres;
        if (!fresh && !nearer) return false;

        if (fresh && c.metres < 0) closest = -1;
        sent = c;
        sentStage = stage;
        sentAt = now;
        return true;
    }

    public synchronized void reset() {
        sent = null;
        sentStage = 0;
        closest = -1;
    }

    private static int stage(double metres) {
        int s = 0;
        if (metres >= 0) for (double d : NEAR) if (metres <= d) s++;
        return s;
    }
}
