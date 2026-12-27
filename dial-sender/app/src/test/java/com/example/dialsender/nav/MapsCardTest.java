package com.example.dialsender.nav;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MapsCardTest {
    @Test
    public void theClassicCardTakesTheDirectionFromThePicture() {
        MapsCard c = MapsCard.of("200 m", "Jl. Sudirman", "10 min · 3,2 km · 12.36 ETA", Turn.RIGHT);
        assertEquals("→ 200 m", c.watchTitle());
        assertEquals("Jl. Sudirman\n10 min · 3,2 km · 12.36 ETA", c.watchBody());
        assertEquals(200, c.metres, 0);
    }

    @Test
    public void withoutADirectionOnlyText() {
        MapsCard c = MapsCard.of("1,5 km", "Jl. Sudirman", null, null);
        assertEquals("1,5 km", c.watchTitle());
        assertEquals("Jl. Sudirman", c.watchBody());
        assertEquals(1500, c.metres, 0.001);
    }

    @Test
    public void theNewCardSaysIt() {
        MapsCard c = MapsCard.of("180 m · Turn right towards Main St", null, "Arrive 20:36", Turn.LEFT);
        assertEquals("→ 180 m", c.watchTitle());
        assertEquals("Turn right towards Main St\nArrive 20:36", c.watchBody());
        assertEquals("← 50 m", MapsCard.of("50 m · Belok kiri menuju Jl. Kanan", null, null, null).watchTitle());
        assertEquals("Putar balik 50 m", MapsCard.of("50 m · Putar balik", null, null, null).watchTitle());
    }

    @Test
    public void wordsThatAreNotATurn() {
        assertNull(MapsCard.said("Jl. Simpang Kiri"));
        assertNull(MapsCard.said("Gang Lurus"));
        assertNull(MapsCard.said("menuju Belok Kanan Cafe"));
        assertNull(MapsCard.said("Turn left, then turn right"));
        assertEquals(Turn.SLIGHT_LEFT, MapsCard.said("Tetap di kiri di percabangan"));
    }

    @Test
    public void whatIsNotADistance() {
        assertTrue(MapsCard.of("Jl. Tol Km 5", "Jakarta", null, null).empty());
        assertTrue(MapsCard.of("Downloading", "12 MB of 40 MB", null, null).empty());
        assertTrue(MapsCard.of("Mengubah rute…", null, null, null).empty());
        assertFalse(MapsCard.of("Anda telah tiba", null, null, null).empty());
    }

    @Test
    public void theTripInTheTextIsNotTheRoad() {
        MapsCard c = MapsCard.of("180 m · Turn right", "10 min · 3.2 km", null, null);
        assertEquals("Turn right", c.road);
        assertEquals("10 min · 3.2 km", c.trip);
    }

    /** The first card of a real route, as the watch showed it. */
    @Test
    public void theStartOfARouteHasNoDistance() {
        MapsCard c = MapsCard.of("0 m", "ke arah Jl. Sudirman", "29 mnt · 2,0 km · PWT: 11.14", Turn.STRAIGHT);
        assertEquals("↑", c.watchTitle());
        assertEquals("ke arah Jl. Sudirman\n29 mnt · 2,0 km · PWT: 11.14", c.watchBody());
        assertEquals(-1, c.metres, 0);
    }

    @Test
    public void cutOnACharacter() {
        assertEquals("→→", MapsCard.cut("→→→", 8));
        assertEquals("abc", MapsCard.cut("abc", 32));
    }
}
