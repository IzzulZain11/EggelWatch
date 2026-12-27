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

    /**
     * The last turn and the last "head towards X" that were sent. At the start of a route Maps swaps between the
     * two every few seconds, so each is compared with its own kind.
     */
    private MapsCard turn, heading;
    private int turnStage;
    private double closest = -1;
    private long sentAt, seenAt;

    /** True when this card should be sent now; it then counts as sent. */
    public synchronized boolean offer(MapsCard c, long now) {
        if (now - seenAt > TRIP_MS) reset();
        seenAt = now;
        boolean started = turn != null || heading != null;
        if (started && now - sentAt < GAP_MS) return false;
        if (started && c.empty()) return false; // "Rerouting…" between two turns

        if (isHeading(c)) {
            if (heading != null && c.road.equals(heading.road)) return false;
            if (turn != null && c.road.equals(turn.road) && c.turn == turn.turn) return false; // its distance is missing
            heading = c;
            turn = null; // the watch now shows the heading, so the turn after it is news again
        } else {
            int stage = stage(c.metres);
            boolean fresh = turn == null
                    || !c.road.equals(turn.road)
                    || c.arriving && !turn.arriving
                    || c.turn != null && c.turn != turn.turn
                    || c.metres >= 0 && closest >= 0 && c.metres > closest + Math.max(100, closest * 0.5);
            boolean nearer = c.metres >= 0 && stage > turnStage;
            if (fresh || c.metres >= 0 && (closest < 0 || c.metres < closest)) closest = c.metres;
            if (!fresh && !nearer) return false;
            turn = c;
            turnStage = stage;
        }
        sentAt = now;
        return true;
    }

    public synchronized void reset() {
        turn = heading = null;
        turnStage = 0;
        closest = -1;
    }

    /** "Head towards X", which has no distance; Maps draws it as a straight arrow. */
    private static boolean isHeading(MapsCard c) {
        return c.metres < 0 && c.turn == Turn.STRAIGHT && !c.arriving;
    }

    private static int stage(double metres) {
        int s = 0;
        if (metres >= 0) for (double d : NEAR) if (metres <= d) s++;
        return s;
    }
}
