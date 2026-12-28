package com.example.dialsender.nav;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Notification;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Process;
import android.service.notification.StatusBarNotification;

import com.example.dialsender.ble.WatchNotificationService;

import org.json.JSONObject;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** A notification through the real service, down to the example kept on the phone. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class MapsNotificationTest {
    private final Context c = RuntimeEnvironment.getApplication();
    private WatchNotificationService service;

    @Before
    public void setUp() {
        c.getSharedPreferences("dial_sender_prefs", Context.MODE_PRIVATE).edit()
                .putString("notif_enabled_packages", MapsCard.PACKAGE).commit();
        MapsSamples.clear(c);
        service = Robolectric.setupService(WatchNotificationService.class);
        service.onListenerConnected();
    }

    private void post(String title, String text, String category, boolean ongoing) {
        Bitmap b = Bitmap.createBitmap(ArrowReaderTest.rightArrow(96), 96, 96, Bitmap.Config.ARGB_8888);
        Notification n = new Notification.Builder(c, "nav").setSmallIcon(android.R.drawable.ic_menu_directions)
                .setContentTitle(title).setContentText(text).setSubText("10 min · 3,2 km")
                .setCategory(category).setOngoing(ongoing).setLargeIcon(b).build();
        service.onNotificationPosted(new StatusBarNotification(MapsCard.PACKAGE, MapsCard.PACKAGE, 1, null,
                Process.myUid(), 0, 0, n, Process.myUserHandle(), 0));
    }

    private Map<String, String> saved() throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        MapsSamples.zip(c, "log", out);
        Map<String, String> files = new HashMap<>();
        ZipInputStream z = new ZipInputStream(new ByteArrayInputStream(out.toByteArray()));
        for (ZipEntry e; (e = z.getNextEntry()) != null; ) {
            ByteArrayOutputStream f = new ByteArrayOutputStream();
            byte[] b = new byte[4096];
            for (int n; (n = z.read(b)) > 0; ) f.write(b, 0, n);
            files.put(e.getName(), new String(f.toByteArray(), StandardCharsets.UTF_8));
        }
        return files;
    }

    @Test
    public void aTurnIsReadFromThePictureAndKept() throws Exception {
        post("200 m", "Jl. Sudirman", Notification.CATEGORY_NAVIGATION, true);
        post("190 m", "Jl. Sudirman", Notification.CATEGORY_NAVIGATION, true);
        assertEquals("one example per turn", 1, MapsSamples.count(c));
        Map<String, String> files = saved();
        JSONObject o = new JSONObject(files.get("samples.jsonl"));
        assertEquals("RIGHT", o.getString("turn"));
        assertEquals("200 m", o.getJSONObject("extras").getString("android.title"));
        assertTrue(files.containsKey(o.getString("largeIcon")));
        String diary = files.get("diary.txt");
        assertTrue(diary, diary.contains("watch not connected") && diary.contains("→ 200 m"));
        assertEquals("log", files.get("ble_log.txt"));
    }

    @Test
    public void otherMapsNotificationsAreNotNavigation() throws Exception {
        post("Sharing your location", "Until you turn this off", Notification.CATEGORY_SERVICE, true);
        post("How was the cafe?", "200 m away", Notification.CATEGORY_RECOMMENDATION, false);
        assertEquals(0, MapsSamples.count(c));
        String diary = saved().get("diary.txt");
        assertTrue(diary, diary.contains("not navigation: clearable=false"));
        assertFalse(MapsCard.of("200 m", "Jl. A", null, null).empty());
    }
}
