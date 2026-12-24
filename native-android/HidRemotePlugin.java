package com.btdaljinac.app;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.Context;
import android.os.Build;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@CapacitorPlugin(name = "HidRemote")
public class HidRemotePlugin extends Plugin {

    private BluetoothHidDevice hidDevice = null;
    private BluetoothDevice connectedHost = null;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();

    private final byte[] hidDescriptor = new byte[] {
        // Keyboard (ID 1)
        (byte) 0x05, (byte) 0x01, (byte) 0x09, (byte) 0x06,
        (byte) 0xA1, (byte) 0x01, (byte) 0x85, (byte) 0x01,
        (byte) 0x05, (byte) 0x07, (byte) 0x19, (byte) 0xE0,
        (byte) 0x29, (byte) 0xE7, (byte) 0x15, (byte) 0x00,
        (byte) 0x25, (byte) 0x01, (byte) 0x75, (byte) 0x01,
        (byte) 0x95, (byte) 0x08, (byte) 0x81, (byte) 0x02,
        (byte) 0x95, (byte) 0x01, (byte) 0x75, (byte) 0x08,
        (byte) 0x81, (byte) 0x03, (byte) 0x95, (byte) 0x06,
        (byte) 0x75, (byte) 0x08, (byte) 0x15, (byte) 0x00,
        (byte) 0x25, (byte) 0x65, (byte) 0x05, (byte) 0x07,
        (byte) 0x19, (byte) 0x00, (byte) 0x29, (byte) 0x65,
        (byte) 0x81, (byte) 0x00, (byte) 0xC0,
        // Mouse (ID 2)
        (byte) 0x05, (byte) 0x01, (byte) 0x09, (byte) 0x02,
        (byte) 0xA1, (byte) 0x01, (byte) 0x85, (byte) 0x02,
        (byte) 0x09, (byte) 0x01, (byte) 0xA1, (byte) 0x00,
        (byte) 0x05, (byte) 0x09, (byte) 0x19, (byte) 0x01,
        (byte) 0x29, (byte) 0x03, (byte) 0x15, (byte) 0x00,
        (byte) 0x25, (byte) 0x01, (byte) 0x95, (byte) 0x03,
        (byte) 0x75, (byte) 0x01, (byte) 0x81, (byte) 0x02,
        (byte) 0x95, (byte) 0x01, (byte) 0x75, (byte) 0x05,
        (byte) 0x81, (byte) 0x03, (byte) 0x05, (byte) 0x01,
        (byte) 0x09, (byte) 0x30, (byte) 0x09, (byte) 0x31,
        (byte) 0x09, (byte) 0x38, (byte) 0x15, (byte) 0x81,
        (byte) 0x25, (byte) 0x7F, (byte) 0x75, (byte) 0x08,
        (byte) 0x95, (byte) 0x03, (byte) 0x81, (byte) 0x06,
        (byte) 0xC0, (byte) 0xC0,
        // Consumer Control (ID 4)
        (byte) 0x05, (byte) 0x0C, (byte) 0x09, (byte) 0x01,
        (byte) 0xA1, (byte) 0x01, (byte) 0x85, (byte) 0x04,
        (byte) 0x15, (byte) 0x00, (byte) 0x26, (byte) 0xFF,
        (byte) 0x03, (byte) 0x19, (byte) 0x00, (byte) 0x2A,
        (byte) 0xFF, (byte) 0x03, (byte) 0x75, (byte) 0x10,
        (byte) 0x95, (byte) 0x01, (byte) 0x81, (byte) 0x00,
        (byte) 0xC0
    };

    private final BluetoothHidDevice.Callback hidCallback = new BluetoothHidDevice.Callback() {
        @Override
        public void onConnectionStateChanged(BluetoothDevice device, int state) {
            if (state == BluetoothProfile.STATE_CONNECTED) {
                connectedHost = device;
                notifyListeners("connectionState", new JSObject().put("connected", true).put("address", device.getAddress()));
            } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                connectedHost = null;
                notifyListeners("connectionState", new JSObject().put("connected", false));
            }
        }
    };

    @SuppressLint("MissingPermission")
    @PluginMethod
    public void startHid(PluginCall call) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            call.reject("Potreban je Android 9 ili noviji.");
            return;
        }
        BluetoothManager manager = (BluetoothManager) getContext().getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothAdapter adapter = manager != null ? manager.getAdapter() : null;
        if (adapter == null) {
            call.reject("Bluetooth nije dostupan.");
            return;
        }
        adapter.getProfileProxy(getContext(), new BluetoothProfile.ServiceListener() {
            @Override
            public void onServiceConnected(int profile, BluetoothProfile proxy) {
                BluetoothHidDevice hid = (BluetoothHidDevice) proxy;
                hidDevice = hid;
                BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings(
                    "BT Daljinac",
                    "Daljinski upravljac",
                    "BTDaljinac",
                    BluetoothHidDevice.SUBCLASS1_COMBO,
                    hidDescriptor
                );
                hid.registerApp(sdp, null, null, executor, hidCallback);
                call.resolve(new JSObject().put("ready", true));
            }

            @Override
            public void onServiceDisconnected(int profile) {
                hidDevice = null;
            }
        }, BluetoothProfile.HID_DEVICE);
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    public void connect(PluginCall call) {
        String address = call.getString("address");
        if (address == null) {
            call.reject("Nedostaje Bluetooth adresa.");
            return;
        }
        BluetoothManager manager = (BluetoothManager) getContext().getSystemService(Context.BLUETOOTH_SERVICE);
        BluetoothDevice device = (manager != null && manager.getAdapter() != null)
            ? manager.getAdapter().getRemoteDevice(address)
            : null;
        if (device == null) {
            call.reject("Uredjaj nije pronadjen.");
            return;
        }
        boolean ok = hidDevice != null && hidDevice.connect(device);
        call.resolve(new JSObject().put("connecting", ok));
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    public void sendMouse(PluginCall call) {
        if (connectedHost == null || hidDevice == null) {
            call.reject("Nije povezano.");
            return;
        }
        byte buttons = call.getInt("buttons", 0).byteValue();
        byte dx = (byte) Math.max(-127, Math.min(127, call.getInt("dx", 0)));
        byte dy = (byte) Math.max(-127, Math.min(127, call.getInt("dy", 0)));
        byte wheel = (byte) Math.max(-127, Math.min(127, call.getInt("wheel", 0)));
        hidDevice.sendReport(connectedHost, 2, new byte[] { buttons, dx, dy, wheel });
        call.resolve();
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    public void sendMedia(PluginCall call) {
        if (connectedHost == null || hidDevice == null) {
            call.reject("Nije povezano.");
            return;
        }
        int code = call.getInt("code", 0);
        byte lo = (byte) (code & 0xFF);
        byte hi = (byte) ((code >> 8) & 0xFF);
        hidDevice.sendReport(connectedHost, 4, new byte[] { lo, hi });
        hidDevice.sendReport(connectedHost, 4, new byte[] { 0x00, 0x00 });
        call.resolve();
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    public void sendKey(PluginCall call) {
        if (connectedHost == null || hidDevice == null) {
            call.reject("Nije povezano.");
            return;
        }
        byte modifier = call.getInt("modifier", 0).byteValue();
        byte keyCode = call.getInt("keyCode", 0).byteValue();
        hidDevice.sendReport(connectedHost, 1, new byte[] { modifier, 0x00, keyCode, 0x00, 0x00, 0x00, 0x00, 0x00 });
        hidDevice.sendReport(connectedHost, 1, new byte[] { 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00 });
        call.resolve();
    }
}
