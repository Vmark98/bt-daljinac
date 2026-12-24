package com.btdaljinac.app;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothHidDevice;
import android.bluetooth.BluetoothHidDeviceAppSdpSettings;
import android.bluetooth.BluetoothManager;
import android.bluetooth.BluetoothProfile;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.os.Build;
import com.getcapacitor.JSArray;
import com.getcapacitor.JSObject;
import com.getcapacitor.Plugin;
import com.getcapacitor.PluginCall;
import com.getcapacitor.PluginMethod;
import com.getcapacitor.annotation.CapacitorPlugin;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@CapacitorPlugin(name = "HidRemote")
public class HidRemotePlugin extends Plugin {

    private BluetoothHidDevice hidDevice = null;
    private BluetoothDevice connectedHost = null;
    private boolean receiverRegistered = false;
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

    private BluetoothAdapter getAdapter() {
        BluetoothManager manager = (BluetoothManager) getContext().getSystemService(Context.BLUETOOTH_SERVICE);
        return manager != null ? manager.getAdapter() : null;
    }

    private final BluetoothHidDevice.Callback hidCallback = new BluetoothHidDevice.Callback() {
        @SuppressLint("MissingPermission")
        @Override
        public void onAppStatusChanged(BluetoothDevice pluggedDevice, boolean registered) {
            JSObject data = new JSObject().put("registered", registered);
            notifyListeners("appStatus", data);
            if (registered && pluggedDevice != null && hidDevice != null) {
                hidDevice.connect(pluggedDevice);
            }
        }

        @SuppressLint("MissingPermission")
        @Override
        public void onConnectionStateChanged(BluetoothDevice device, int state) {
            if (state == BluetoothProfile.STATE_CONNECTED) {
                connectedHost = device;
                String name = device.getName() != null ? device.getName() : device.getAddress();
                notifyListeners("connectionState", new JSObject()
                    .put("connected", true)
                    .put("name", name)
                    .put("address", device.getAddress()));
            } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                connectedHost = null;
                notifyListeners("connectionState", new JSObject().put("connected", false));
            }
        }
    };

    private final BroadcastReceiver scanReceiver = new BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        @Override
        public void onReceive(Context context, Intent intent) {
            String action = intent.getAction();
            if (BluetoothDevice.ACTION_FOUND.equals(action)) {
                BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                if (device != null && device.getAddress() != null) {
                    String name = device.getName() != null ? device.getName() : "Nepoznat uređaj";
                    notifyListeners("deviceFound", new JSObject()
                        .put("name", name)
                        .put("address", device.getAddress())
                        .put("paired", device.getBondState() == BluetoothDevice.BOND_BONDED));
                }
            } else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(action)) {
                BluetoothDevice device = intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
                int state = intent.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE);
                if (device != null && state == BluetoothDevice.BOND_BONDED && hidDevice != null) {
                    hidDevice.connect(device);
                }
            }
        }
    };

    private void ensureReceiver() {
        if (receiverRegistered) return;
        IntentFilter filter = new IntentFilter();
        filter.addAction(BluetoothDevice.ACTION_FOUND);
        filter.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            getContext().registerReceiver(scanReceiver, filter, Context.RECEIVER_EXPORTED);
        } else {
            getContext().registerReceiver(scanReceiver, filter);
        }
        receiverRegistered = true;
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    public void startHid(PluginCall call) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            call.reject("Potreban je Android 9 ili noviji.");
            return;
        }
        BluetoothAdapter adapter = getAdapter();
        if (adapter == null) {
            call.reject("Bluetooth nije dostupan.");
            return;
        }
        ensureReceiver();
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
                boolean started = hid.registerApp(sdp, null, null, executor, hidCallback);
                call.resolve(new JSObject().put("ready", started));
            }

            @Override
            public void onServiceDisconnected(int profile) {
                hidDevice = null;
            }
        }, BluetoothProfile.HID_DEVICE);
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    public void getPairedDevices(PluginCall call) {
        BluetoothAdapter adapter = getAdapter();
        JSArray list = new JSArray();
        if (adapter != null) {
            Set<BluetoothDevice> bonded = adapter.getBondedDevices();
            if (bonded != null) {
                for (BluetoothDevice d : bonded) {
                    String name = d.getName() != null ? d.getName() : d.getAddress();
                    list.put(new JSObject()
                        .put("name", name)
                        .put("address", d.getAddress())
                        .put("paired", true));
                }
            }
        }
        call.resolve(new JSObject().put("devices", list));
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    public void scanDevices(PluginCall call) {
        BluetoothAdapter adapter = getAdapter();
        if (adapter == null) {
            call.reject("Bluetooth nije dostupan.");
            return;
        }
        ensureReceiver();
        if (adapter.isDiscovering()) {
            adapter.cancelDiscovery();
        }
        boolean ok = adapter.startDiscovery();
        call.resolve(new JSObject().put("scanning", ok));
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    public void connect(PluginCall call) {
        String address = call.getString("address");
        if (address == null) {
            call.reject("Nedostaje Bluetooth adresa.");
            return;
        }
        BluetoothAdapter adapter = getAdapter();
        if (adapter == null) {
            call.reject("Bluetooth nije dostupan.");
            return;
        }
        if (adapter.isDiscovering()) {
            adapter.cancelDiscovery();
        }
        BluetoothDevice device = adapter.getRemoteDevice(address);
        if (device == null) {
            call.reject("Uređaj nije pronađen.");
            return;
        }
