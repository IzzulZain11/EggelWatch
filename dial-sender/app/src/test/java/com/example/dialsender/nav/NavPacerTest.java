package com.example.dialsender.nav;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class NavPacerTest {
    private final NavPacer p = new NavPacer();
    private long now = 1_000_000;

    private boolean offer(String distance, String road, Turn turn) {
        now += 1000;
        return p.offer(MapsCard.of(distance, road, "10 min", turn), now);
    }

    @Test
    public void aWholeApproachBuzzesFourTimes() {
        int sent = 0;
        for (int m = 1200; m >= 0; m -= 10) if (offer(m + " m", "Jl. Sudirman", Turn.RIGHT)) sent++;
        assertEquals(4, sent); // first, 500, 200, 50
    }

    @Test
    public void aNewTurnAndItsHeldBackUpdate() {
        assertTrue(offer("40 m", "Jl. A", Turn.RIGHT));
        assertFalse(offer("30 m", "Jl. A", Turn.RIGHT));
        assertFalse("too soon", offer("900 m", "Jl. B", Turn.LEFT));
        now += 4000;
        assertTrue("but not lost", offer("890 m", "Jl. B", Turn.LEFT));
    }

    @Test
    public void theNextTurnIntoTheSameRoad() {
        assertTrue(offer("40 m", "Jl. A", Turn.RIGHT));
        now += 10_000;
        assertTrue(offer("700 m", "Jl. A", Turn.RIGHT));
    }

    @Test
    public void noiseIsSilent() {
        assertTrue(offer("300 m", "Jl. A", Turn.RIGHT));
        now += 10_000;
        assertFalse("distance missing", offer("", "Jl. A", Turn.RIGHT));
        assertFalse("picture unread", offer("290 m", "Jl. A", null));
        assertFalse("GPS drift", offer("340 m", "Jl. A", Turn.RIGHT));
        assertFalse("rerouting", offer("Mengubah rute…", "", null));
        assertFalse(offer("280 m", "Jl. A", Turn.RIGHT));
    }

    @Test
    public void aNewTripStartsOver() {
        assertTrue(offer("300 m", "Jl. A", Turn.RIGHT));
        now += NavPacer.TRIP_MS + 1;
        assertTrue(offer("300 m", "Jl. A", Turn.RIGHT));
    }
}
