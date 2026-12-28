package com.example.dialsender.nav;

import android.app.Notification;
import android.content.Context;
import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import android.os.Build;
import android.os.Bundle;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Arrays;
import java.util.Date;
import java.util.Locale;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Examples of Maps' notifications, kept on the phone to learn where the direction is and to improve
 * {@link ArrowReader}. They hold road names, so they never leave the phone by themselves: they are in the app's
 * no-backup folder and go out only through "Save" in Developer tools. One line per different picture or road.
 */
public final class MapsSamples {
    private static final int MAX_LINES = 400, MAX_PICTURES = 100;
    private static final String LINES = "samples.jsonl", DIARY = "diary.txt";
    private static final int MAX_DIARY = 300_000;

    private static String last = "";
    private static String lastEvent = "";
    private static int repeats;

    private MapsSamples() {
    }

    private static File dir(Context c) {
        return new File(c.getNoBackupFilesDir(), "maps_samples");
    }

    /** @param large the notification's large icon, or null */
    public static synchronized void add(Context c, Notification n, String channel, Bitmap large, Turn icon, MapsCard card) {
        try {
            String picture = large == null ? "" : "large_" + hash(large) + ".png";
            String key = picture + "|" + card.road;
            if (key.equals(last)) return;
            last = key;
            File d = dir(c);
            if (!d.isDirectory() && !d.mkdirs()) return;
            File lines = new File(d, LINES);
            if (count(lines) >= MAX_LINES) return;

            JSONObject o = new JSONObject();
            o.put("time", new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(new Date()));
            o.put("category", String.valueOf(n.category));
            o.put("channel", String.valueOf(channel));
            o.put("largeIcon", picture);
            o.put("smallIcon", smallIconName(c, n));
            o.put("customView", n.contentView != null || n.bigContentView != null);
            o.put("iconTurn", String.valueOf(icon));
            o.put("turn", String.valueOf(card.turn));
            JSONObject extras = new JSONObject();
            Bundle b = n.extras;
            for (String k : b.keySet()) {
                Object v = b.get(k);
                if (v instanceof CharSequence || v instanceof Number || v instanceof Boolean) extras.put(k, String.valueOf(v));
                else if (v instanceof CharSequence[]) extras.put(k, Arrays.toString((CharSequence[]) v));
                else if (v != null) extras.put(k, "<" + v.getClass().getSimpleName() + ">");
            }
            o.put("extras", extras);

            if (large != null) {
                File f = new File(d, picture);
                String[] all = d.list();
                if (!f.exists() && all != null && all.length <= MAX_PICTURES)
                    try (OutputStream out = new FileOutputStream(f)) {
                        large.compress(Bitmap.CompressFormat.PNG, 100, out);
                    }
            }
            try (OutputStream out = new FileOutputStream(lines, true)) {
                out.write((o + "\n").getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignored) {
            // A sample is never worth losing the notification for.
        }
    }

    /**
     * What happened to each Maps update, with the time, to tell "Maps posted nothing" from "not recognised", "held
     * back" and "watch not connected". The same event in a row is only counted.
     */
    public static synchronized void event(Context c, String what, String detail) {
        if (what.equals(lastEvent)) {
            repeats++;
            return;
        }
        String time = new SimpleDateFormat("MM-dd HH:mm:ss", Locale.US).format(new Date());
        String s = (repeats > 0 ? time + " (" + repeats + " more: " + lastEvent + ")\n" : "")
                + time + " " + what + (detail.isEmpty() ? "" : " | " + detail.replace('\n', ' ')) + "\n";
        lastEvent = what;
        repeats = 0;
        File d = dir(c), f = new File(d, DIARY);
        if (!d.isDirectory() && !d.mkdirs()) return;
        try (OutputStream out = new FileOutputStream(f, f.length() < MAX_DIARY)) { // full: start again
            out.write(s.getBytes(StandardCharsets.UTF_8));
        } catch (IOException ignored) {
            // As above.
        }
    }

    public static synchronized int count(Context c) {
        try {
            return count(new File(dir(c), LINES));
        } catch (IOException e) {
            return 0;
        }
    }

    /** @param bleLog the Bluetooth log, which is only in memory; it goes in as ble_log.txt */
    public static synchronized void zip(Context c, String bleLog, OutputStream to) throws IOException {
        try (ZipOutputStream z = new ZipOutputStream(to)) {
            z.putNextEntry(new ZipEntry("ble_log.txt"));
            z.write(bleLog.getBytes(StandardCharsets.UTF_8));
            z.closeEntry();
            File[] files = dir(c).listFiles();
            if (files == null) return;
            for (File f : files) {
                z.putNextEntry(new ZipEntry(f.getName()));
                try (InputStream in = new FileInputStream(f)) {
                    byte[] b = new byte[8192];
                    for (int n; (n = in.read(b)) > 0; ) z.write(b, 0, n);
                }
                z.closeEntry();
            }
        }
    }

    public static synchronized void clear(Context c) {
        File[] files = dir(c).listFiles();
        if (files != null) for (File f : files) f.delete();
        last = "";
        lastEvent = "";
        repeats = 0;
    }

    private static int count(File f) throws IOException {
        if (!f.exists()) return 0;
        int n = 0;
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[8192];
            for (int r; (r = in.read(b)) > 0; ) for (int i = 0; i < r; i++) if (b[i] == '\n') n++;
        }
        return n;
    }

    private static String hash(Bitmap b) {
        int[] px = new int[b.getWidth() * b.getHeight()];
        b.getPixels(px, 0, b.getWidth(), 0, 0, b.getWidth(), b.getHeight());
        return Integer.toHexString(31 * Arrays.hashCode(px) + b.getWidth());
    }

    /** Maps may name its status bar icon after the turn; its resource name tells. */
    private static String smallIconName(Context c, Notification n) {
        try {
            Icon i = n.getSmallIcon();
            if (i == null) return "";
            if (Build.VERSION.SDK_INT < 28 || i.getType() != Icon.TYPE_RESOURCE) return "<not a resource>";
            Resources r = c.getPackageManager().getResourcesForApplication(MapsCard.PACKAGE);
            return r.getResourceEntryName(i.getResId());
        } catch (Exception e) {
            return "?";
        }
    }
}
