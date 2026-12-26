package com.example.dialsender.ble;

/**
 * This fork never flashes the watch. The Tempo 4 Active (AM05LE_TEMPO_4) shares its prototype name with the
 * Kronos Thunder that Fogg's firmware work targets, but its firmware has never been checked against it, and a
 * wrong file bricks the watch. Checked by the screens (to explain) and by {@link FirmwareUpdater} (to refuse).
 */
public final class FirmwareLock {
    private static final boolean LOCKED = true;

    private FirmwareLock() {
    }

    public static boolean locked() {
        return LOCKED;
    }
}
