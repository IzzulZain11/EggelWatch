package com.example.dialsender.ble;

import android.app.Notification;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import androidx.core.app.NotificationCompat;

import com.example.dialsender.nav.ArrowReader;
import com.example.dialsender.nav.MapsCard;
import com.example.dialsender.nav.MapsSamples;
import com.example.dialsender.nav.NavPacer;
import com.example.dialsender.nav.Turn;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class WatchNotificationService extends NotificationListenerService {

    /** Follow the language chosen in the app, not the system one. */
    @Override
    protected void attachBaseContext(android.content.Context base) {
        super.attachBaseContext(com.example.dialsender.LocaleHelper.wrap(base));
    }


    private static final String PREF_NAME = "dial_sender_prefs";
    private static final String PREF_NOTIF_PACKAGES = "notif_enabled_packages";
    private static final int CATEGORY_CALL = 1;
    private static final int CATEGORY_MESSAGE = 127; // 0x7F = generic message category in watch firmware

    private final NavPacer pacer = new NavPacer();

    private SharedPreferences prefs;
    private Set<String> enabledPackages = new HashSet<>();
    private SharedPreferences.OnSharedPreferenceChangeListener prefListener;

    @Override
    public void onListenerConnected() {
        super.onListenerConnected();
        prefs = getSharedPreferences(PREF_NAME, MODE_PRIVATE);
        reloadPackages();
        prefListener = (p, key) -> {
            if (PREF_NOTIF_PACKAGES.equals(key)) reloadPackages();
        };
        prefs.registerOnSharedPreferenceChangeListener(prefListener);
        MapsSamples.event(this, "listener connected, process " + android.os.Process.myPid(), "");
    }

    @Override
    public void onListenerDisconnected() {
        super.onListenerDisconnected();
        if (prefs != null && prefListener != null) {
            prefs.unregisterOnSharedPreferenceChangeListener(prefListener);
        }
        MapsSamples.event(this, "listener disconnected", "");
        // Ask for it back: some phones unbind it to save battery and would leave it so.
        requestRebind(new android.content.ComponentName(this, WatchNotificationService.class));
    }

    private void reloadPackages() {
        String saved = prefs.getString(PREF_NOTIF_PACKAGES, "");
        enabledPackages = new HashSet<>(Arrays.asList(saved.split(",")));
        enabledPackages.remove("");
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        if (sbn == null) return;

        String pkg = sbn.getPackageName();
        // Before the connection check: examples are worth keeping without the watch too.
        if (isNavigation(sbn)) {
            if (enabledPackages.contains(pkg)) onNavigation(sbn);
            else MapsSamples.event(this, "maps is off in Message Notifications", "");
            return;
        }
        if (MapsCard.PACKAGE.equals(pkg)) {
            Notification n = sbn.getNotification();
            MapsSamples.event(this, "not navigation: clearable=" + sbn.isClearable() + " category=" + n.category
                    + " flags=" + Integer.toHexString(n.flags) + screen(),
                    n.extras.getCharSequence(NotificationCompat.EXTRA_TITLE) + " / " + n.extras.getCharSequence(NotificationCompat.EXTRA_TEXT));
        }

        BleManager ble = BleManager.getInstance(getApplicationContext());
        if (!ble.isSessionReady()) return;

        // Skip our own notifications
        if (pkg.equals(getPackageName())) return;

        // Check whitelist
        if (!enabledPackages.contains(pkg)) return;

        // Skip ongoing/non-clearable notifications (service, media)
        if (!sbn.isClearable()) return;

        // Skip group summary notifications (no real content)
        if ((sbn.getNotification().flags & Notification.FLAG_GROUP_SUMMARY) != 0) return;

        Notification notif = sbn.getNotification();
        Bundle extras = notif.extras;

        String title = extras.getString(NotificationCompat.EXTRA_TITLE, "");
        CharSequence bigText = extras.getCharSequence(NotificationCompat.EXTRA_BIG_TEXT);
        String content = bigText != null ? bigText.toString()
                : extras.getString(NotificationCompat.EXTRA_TEXT, "");

        int category = Notification.CATEGORY_CALL.equals(notif.category) ? CATEGORY_CALL : CATEGORY_MESSAGE;

        // From the SMS app and with a number: the watch can answer it.
        String phone = "";
        if (pkg.equals(android.provider.Telephony.Sms.getDefaultSmsPackage(this)) && !SmsReplies.load(this).isEmpty())
            phone = SmsReplies.number(notif);
        ble.sendNotification(category, title, content, pkg, phone);
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        if (sbn == null || !isNavigation(sbn)) return;
        pacer.reset();
        MapsSamples.event(this, "maps removed its notification" + screen(), "");
    }

    /** Google Maps while it guides; not its downloads or location sharing, which are ongoing too. */
    private static boolean isNavigation(StatusBarNotification sbn) {
        if (!MapsCard.PACKAGE.equals(sbn.getPackageName()) || sbn.isClearable()) return false;
        Notification n = sbn.getNotification();
        if ((n.flags & Notification.FLAG_GROUP_SUMMARY) != 0) return false;
        return Notification.CATEGORY_NAVIGATION.equals(n.category) || !card(n, null).empty();
    }

    private static MapsCard card(Notification n, Turn icon) {
        return MapsCard.of(n.extras.getCharSequence(NotificationCompat.EXTRA_TITLE),
                n.extras.getCharSequence(NotificationCompat.EXTRA_TEXT),
                n.extras.getCharSequence(NotificationCompat.EXTRA_SUB_TEXT), icon);
    }

    private void onNavigation(StatusBarNotification sbn) {
        Notification n = sbn.getNotification();
        Bitmap large = largeIcon(n);
        Turn icon = null;
        if (large != null) {
            int w = large.getWidth(), h = large.getHeight();
            int[] px = new int[w * h];
            large.getPixels(px, 0, w, 0, 0, w, h);
            icon = ArrowReader.read(px, w, h);
        }
        MapsCard card = card(n, icon);
        MapsSamples.add(this, n, android.os.Build.VERSION.SDK_INT >= 26 ? n.getChannelId() : "", large, icon, card);

        BleManager ble = BleManager.getInstance(getApplicationContext());
        String detail = card.watchTitle() + " / " + card.road;
        if (card.watchTitle().isEmpty()) {
            MapsSamples.event(this, "no text" + screen(), "");
        } else if (!ble.isSessionReady()) {
            MapsSamples.event(this, "watch not connected" + screen(), detail);
        } else if (pacer.offer(card, android.os.SystemClock.elapsedRealtime())) {
            ble.sendNotification(CATEGORY_MESSAGE, card.watchTitle(), card.watchBody(), sbn.getPackageName());
            MapsSamples.event(this, "sent " + card.watchTitle() + screen(), card.road);
        } else {
            MapsSamples.event(this, "held back" + screen(), detail);
        }
    }

    private String screen() {
        android.os.PowerManager pm = getSystemService(android.os.PowerManager.class);
        return pm != null && pm.isInteractive() ? ", screen on" : ", screen off";
    }

    /** The large icon as readable pixels, at most 256 px a side, or null. */
    private Bitmap largeIcon(Notification n) {
        try {
            android.graphics.drawable.Icon i = n.getLargeIcon();
            android.graphics.drawable.Drawable d = i == null ? null : i.loadDrawable(this);
            if (d == null) return null;
            int w = d.getIntrinsicWidth(), h = d.getIntrinsicHeight();
            if (w <= 0 || h <= 0) return null;
            float k = Math.min(1f, 256f / Math.max(w, h));
            Bitmap b = Bitmap.createBitmap(Math.max(1, Math.round(w * k)), Math.max(1, Math.round(h * k)), Bitmap.Config.ARGB_8888);
            d.setBounds(0, 0, b.getWidth(), b.getHeight());
            d.draw(new android.graphics.Canvas(b));
            return b;
        } catch (Exception e) {
            return null; // another app's picture: never a reason to lose the text
        }
    }
}
