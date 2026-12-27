package com.example.dialsender.nav;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * One Google Maps navigation notification, read into distance, direction and road. Two layouts are reported by
 * other projects that read them (PebbleNTN issue 55): title "70 m" with the road as text, and title
 * "180 m · Turn right towards Main St". In both, the sub text is the rest of the trip, never the next turn.
 */
public final class MapsCard {
    public static final String PACKAGE = "com.google.android.apps.maps";

    /** The watch keeps 32 bytes of title and 250 of content (BleManager.sendNotification). */
    static final int TITLE_BYTES = 32, BODY_BYTES = 250;

    private static final Pattern DISTANCE =
            Pattern.compile("(?<![\\p{L}\\d.,])(\\d+(?:[.,]\\d+)?)[\\s\\u00A0\\u202F]*(km|m|mi|ft|yd)(?![\\p{L}\\d])", Pattern.CASE_INSENSITIVE);
    /** What follows is a place name, which may well contain "Kiri" or "Right". */
    private static final Pattern PLACE = Pattern.compile("\\b(menuju|ke arah|towards?|onto|hacia)\\b");
    private static final Pattern U = Pattern.compile("\\b(putar balik|berputar balik|u-turn|cambio de sentido)\\b");
    private static final Pattern SLIGHT = Pattern.compile("\\b(serong|sedikit|agak|tetap di|ambil jalur|slight|keep|bear|ligeramente|mantente)\\b");
    private static final Pattern VERB = Pattern.compile("\\b(belok|berbelok|menikung|ambil|turn|sharp|take|gira|tuerce)\\b");
    private static final Pattern LEFT = Pattern.compile("\\b(kiri|left|izquierda)\\b");
    private static final Pattern RIGHT = Pattern.compile("\\b(kanan|right|derecha)\\b");
    private static final Pattern STRAIGHT = Pattern.compile("\\b(lurus terus|terus lurus|jalan lurus|tetap lurus|go straight|continue straight|sigue recto)\\b");
    private static final Pattern ARRIVE = Pattern.compile("\\b(tiba|sampai|tujuan anda|arrived?|your destination|has llegado)\\b");

    /** Time left or arrival time: the rest of the trip, wherever Maps writes it. It changes every minute. */
    private static final Pattern TRIP =
            Pattern.compile("\\d\\s*(min|mnt|menit|jam|hr|h)\\b|\\beta\\b|\\b\\d{1,2}[:.]\\d{2}\\b", Pattern.CASE_INSENSITIVE);

    /** Metres to the next turn, or -1. */
    public final double metres;
    /** The distance as Maps wrote it, or "". */
    public final String distance;
    public final Turn turn;
    /** The road or instruction, without the distance. */
    public final String road;
    /** The rest of the trip (time, distance, arrival). */
    public final String trip;
    public final boolean arriving;

    private MapsCard(double metres, String distance, Turn turn, String road, String trip, boolean arriving) {
        this.metres = metres;
        this.distance = distance;
        this.turn = turn;
        this.road = road;
        this.trip = trip;
        this.arriving = arriving;
    }

    /** @param icon what {@link ArrowReader} saw in the picture; words in the text win over it */
    public static MapsCard of(CharSequence title, CharSequence text, CharSequence sub, Turn icon) {
        String t = clean(title), x = clean(text), trip = clean(sub);
        if (TRIP.matcher(x).find()) {
            if (trip.isEmpty()) trip = x;
            x = "";
        }
        double metres = -1;
        String distance = "";
        Matcher m = DISTANCE.matcher(t);
        boolean inTitle = m.find();
        if (!inTitle) {
            m = DISTANCE.matcher(x);
            // Only at the start of the text: "Jl. Tol Km 5 m" is a place, not a distance to the turn.
            if (!(m.find() && m.start() == 0)) m = null;
        }
        if (m != null) {
            distance = m.group();
            metres = metres(m.group(1), m.group(2));
            String written = distance;
            if (metres == 0) { // how a route starts, before Maps knows; seen on the watch as "↑ 0 m"
                metres = -1;
                distance = "";
            }
            String left = trimSeparators((inTitle ? t : x).replace(written, " "));
            if (inTitle) t = left;
            else x = left;
        }
        String road = t.isEmpty() ? x : x.isEmpty() || x.equals(t) ? t : t + "\n" + x;
        Turn said = said(road);
        return new MapsCard(metres, distance, said != null ? said : icon, road, trip,
                ARRIVE.matcher(road.toLowerCase(Locale.ROOT)).find());
    }

    /** The direction in the words, if they give one and only one. */
    static Turn said(String instruction) {
        String s = instruction.toLowerCase(Locale.ROOT);
        Matcher place = PLACE.matcher(s);
        if (place.find()) s = s.substring(0, place.start());
        if (U.matcher(s).find()) return Turn.U_TURN;
        boolean left = LEFT.matcher(s).find(), right = RIGHT.matcher(s).find();
        if (left && right) return null;
        if (left || right) {
            if (SLIGHT.matcher(s).find()) return left ? Turn.SLIGHT_LEFT : Turn.SLIGHT_RIGHT;
            return !VERB.matcher(s).find() ? null : left ? Turn.LEFT : Turn.RIGHT;
        }
        return STRAIGHT.matcher(s).find() ? Turn.STRAIGHT : null;
    }

    /** Nothing here about where to go: "Rerouting…", "Searching for GPS…". */
    public boolean empty() {
        return metres < 0 && turn == null && !arriving;
    }

    /** "→ 200 m", "Putar balik 50 m", "200 m", or the road when there is neither. */
    public String watchTitle() {
        String s = ((turn == null ? "" : turn.label) + " " + distance).trim();
        return cut(s.isEmpty() ? road.replace('\n', ' ') : s, TITLE_BYTES);
    }

    public String watchBody() {
        String head = metres < 0 && turn == null ? "" : road;
        return cut(head.isEmpty() ? trip : trip.isEmpty() ? head : head + "\n" + trip, BODY_BYTES);
    }

    private static double metres(String number, String unit) {
        double v = Double.parseDouble(number.replace(',', '.'));
        switch (unit.toLowerCase(Locale.ROOT)) {
            case "km": return v * 1000;
            case "mi": return v * 1609.344;
            case "ft": return v * 0.3048;
            case "yd": return v * 0.9144;
            default:   return v;
        }
    }

    private static String clean(CharSequence s) {
        return s == null ? "" : s.toString().replaceAll("[\\s\\u00A0\\u202F]+", " ").trim();
    }

    private static String trimSeparators(String s) {
        return s.replaceAll("^[\\s·•|,:–—-]+|[\\s·•|,:–—-]+$", "").replaceAll("\\s+", " ");
    }

    /** At most {@code max} UTF-8 bytes, never half a character. */
    static String cut(String s, int max) {
        int end = s.length();
        while (s.substring(0, end).getBytes(StandardCharsets.UTF_8).length > max)
            end = s.offsetByCodePoints(end, -1);
        return s.substring(0, end);
    }
}
