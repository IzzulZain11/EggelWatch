package com.example.dialsender.ble;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import android.bluetooth.BluetoothGatt;
import android.bluetooth.BluetoothGattCallback;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.shadows.ShadowLooper;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;

/** One failed Bluetooth write must not silence every notification after it. */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 33)
public class BleManagerWriteFailureTest {
    private static Field field(String name) throws Exception {
        Field f = BleManager.class.getDeclaredField(name);
        f.setAccessible(true);
        return f;
    }

    @Test
    public void theQueueIsFreeAgainAfterFailedWrites() throws Exception {
        Constructor<BleManager> k = BleManager.class.getDeclaredConstructor(android.content.Context.class);
        k.setAccessible(true);
        BleManager m = k.newInstance(RuntimeEnvironment.getApplication());
        BluetoothGattCallback cb = null;
        for (Field f : BleManager.class.getDeclaredFields())
            if (BluetoothGattCallback.class.isAssignableFrom(f.getType())) {
                f.setAccessible(true);
                cb = (BluetoothGattCallback) f.get(m);
            }
        Field sending = field("isSending");
        for (int i = 0; i < 4; i++) { // the write and its three retries
            sending.set(m, true);
            cb.onCharacteristicWrite(null, null, BluetoothGatt.GATT_FAILURE);
            ShadowLooper.idleMainLooper(400, java.util.concurrent.TimeUnit.MILLISECONDS);
        }
        assertEquals(false, sending.get(m));
        assertEquals(0, field("writeRetryCount").getInt(m));
        assertTrue(BleManager.getLogText().contains("Write failed"));
    }
}
