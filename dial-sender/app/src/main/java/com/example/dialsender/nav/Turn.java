package com.example.dialsender.nav;

/**
 * A direction the watch can show. Symbols are the ones seen drawn on a Tempo 4 Active (photo, 2026-12-26):
 * ← ↑ → ↖ ↗. It draws nothing for ↰ ↱ ⬅ ➡, and ↓ ↙ ↘ are untested, so a U-turn is written in words.
 */
public enum Turn {
    LEFT("←"),
    RIGHT("→"),
    STRAIGHT("↑"),
    SLIGHT_LEFT("↖"),
    SLIGHT_RIGHT("↗"),
    U_TURN("Putar balik");

    public final String label;

    Turn(String label) {
        this.label = label;
    }
}
