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
    private BluetoothHidDevice hidDevice;
    private BluetoothDevice connectedHost;
    private boolean receiverRegistered;
    private final ExecutorService executor = Executors.newSingleThreadExecutor();
    private final byte[] hidDescriptor = new byte[] {
        5, 1, 9, 6, -95, 1, -123, 1, 5, 7, 25, -32, 41, -25, 21, 0,
        37, 1, 117, 1, -107, 8, -127, 2, -107, 1, 117, 8, -127, 3, -107, 6,
        117, 8, 21, 0, 37, 101, 5, 7, 25, 0, 41, 101, -127, 0, -64,
        5, 1, 9, 2, -95, 1, -123, 2, 9, 1, -95, 0, 5, 9, 25, 1,
        41, 3, 21, 0, 37, 1, -107, 3, 117, 1, -127, 2, -107, 1, 117, 5,
        -127, 3, 5, 1, 9, 48, 9, 49, 9, 56, 21, -127, 37, 127, 117, 8,
        -107, 3, -127, 6, -64, -64,
        5, 12, 9, 1, -95, 1, -123, 4, 21, 0, 38, -1, 3, 25, 0, 42,
        -1, 3, 117, 16, -107, 1, -127, 0, -64
    };

    private BluetoothAdapter getAdapter() {
        BluetoothManager m = (BluetoothManager) getContext().getSystemService(Context.BLUETOOTH_SERVICE);
        return m != null ? m.getAdapter() : null;
    }

    private final BluetoothHidDevice.Callback hidCallback = new BluetoothHidDevice.Callback() {
        @SuppressLint("MissingPermission")
        @Override
        public void onAppStatusChanged(BluetoothDevice plugged, boolean registered) {
            notifyListeners("appStatus", new JSObject().put("registered", registered));
            if (registered && plugged != null && hidDevice != null) hidDevice.connect(plugged);
        }

        @SuppressLint("MissingPermission")
        @Override
        public void onConnectionStateChanged(BluetoothDevice d, int state) {
            if (state == BluetoothProfile.STATE_CONNECTED) {
                connectedHost = d;
                String n = d.getName() != null ? d.getName() : d.getAddress();
                notifyListeners("connectionState", new JSObject().put("connected", true).put("name", n).put("address", d.getAddress()));
            } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                connectedHost = null;
                notifyListeners("connectionState", new JSObject().put("connected", false));
            }
        }
    };

    private final BroadcastReceiver scanReceiver = new BroadcastReceiver() {
        @SuppressLint("MissingPermission")
        @Override
        public void onReceive(Context ctx, Intent i) {
            String a = i.getAction();
            BluetoothDevice d = i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE);
            if (d == null) return;
            if (BluetoothDevice.ACTION_FOUND.equals(a) && d.getAddress() != null) {
                String n = d.getName() != null ? d.getName() : "Nepoznat uredjaj";
                notifyListeners("deviceFound", new JSObject().put("name", n).put("address", d.getAddress()).put("paired", d.getBondState() == BluetoothDevice.BOND_BONDED));
            } else if (BluetoothDevice.ACTION_BOND_STATE_CHANGED.equals(a)) {
                int s = i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.BOND_NONE);
                if (s == BluetoothDevice.BOND_BONDED && hidDevice != null) hidDevice.connect(d);
            }
        }
    };

    private void ensureReceiver() {
        if (receiverRegistered) return;
        IntentFilter f = new IntentFilter(BluetoothDevice.ACTION_FOUND);
        f.addAction(BluetoothDevice.ACTION_BOND_STATE_CHANGED);
        if (Build.VERSION.SDK_INT >= 33) getContext().registerReceiver(scanReceiver, f, Context.RECEIVER_EXPORTED);
        else getContext().registerReceiver(scanReceiver, f);
        receiverRegistered = true;
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    public void startHid(PluginCall call) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) { call.reject("Android 9+"); return; }
        BluetoothAdapter a = getAdapter();
        if (a == null) { call.reject("Nema Bluetooth-a"); return; }
        ensureReceiver();
        a.getProfileProxy(getContext(), new BluetoothProfile.ServiceListener() {
            @Override
            public void onServiceConnected(int p, BluetoothProfile proxy) {
                hidDevice = (BluetoothHidDevice) proxy;
                BluetoothHidDeviceAppSdpSettings sdp = new BluetoothHidDeviceAppSdpSettings("BT Daljinac", "Daljinski", "BTDaljinac", BluetoothHidDevice.SUBCLASS1_COMBO, hidDescriptor);
                call.resolve(new JSObject().put("ready", hidDevice.registerApp(sdp, null, null, executor, hidCallback)));
            }
            @Override
            public void onServiceDisconnected(int p) { hidDevice = null; }
        }, BluetoothProfile.HID_DEVICE);
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    public void getPairedDevices(PluginCall call) {
        BluetoothAdapter a = getAdapter();
        JSArray list = new JSArray();
        Set<BluetoothDevice> bonded = a != null ? a.getBondedDevices() : null;
        if (bonded != null) {
            for (BluetoothDevice d : bonded) {
                String n = d.getName() != null ? d.getName() : d.getAddress();
                list.put(new JSObject().put("name", n).put("address", d.getAddress()).put("paired", true));
            }
        }
        call.resolve(new JSObject().put("devices", list));
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    public void scanDevices(PluginCall call) {
        BluetoothAdapter a = getAdapter();
        if (a == null) { call.reject("Nema Bluetooth-a"); return; }
        ensureReceiver();
        if (a.isDiscovering()) a.cancelDiscovery();
        call.resolve(new JSObject().put("scanning", a.startDiscovery()));
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    public void connect(PluginCall call) {
        String addr = call.getString("address");
        BluetoothAdapter a = getAdapter();
        if (addr == null || a == null) { call.reject("Nema adrese"); return; }
        if (a.isDiscovering()) a.cancelDiscovery();
        BluetoothDevice d = a.getRemoteDevice(addr);
        if (d == null) { call.reject("Nije pronadjen"); return; }
        ensureReceiver();
        if (d.getBondState() != BluetoothDevice.BOND_BONDED) {
            d.createBond();
            call.resolve(new JSObject().put("connecting", true).put("bonding", true));
            return;
        }
        call.resolve(new JSObject().put("connecting", hidDevice != null && hidDevice.connect(d)).put("bonding", false));
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    public void sendMouse(PluginCall call) {
        if (connectedHost == null || hidDevice == null) { call.reject("Nije povezano"); return; }
        byte b = call.getInt("buttons", 0).byteValue();
        byte dx = (byte) Math.max(-127, Math.min(127, call.getInt("dx", 0)));
        byte dy = (byte) Math.max(-127, Math.min(127, call.getInt("dy", 0)));
        byte w = (byte) Math.max(-127, Math.min(127, call.getInt("wheel", 0)));
        hidDevice.sendReport(connectedHost, 2, new byte[] { b, dx, dy, w });
        call.resolve();
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    public void sendMedia(PluginCall call) {
        if (connectedHost == null || hidDevice == null) { call.reject("Nije povezano"); return; }
        int c = call.getInt("code", 0);
        hidDevice.sendReport(connectedHost, 4, new byte[] { (byte) (c & 0xFF), (byte) ((c >> 8) & 0xFF) });
        hidDevice.sendReport(connectedHost, 4, new byte[] { 0, 0 });
        call.resolve();
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    public void sendKey(PluginCall call) {
        if (connectedHost == null || hidDevice == null) { call.reject("Nije povezano"); return; }
        byte m = call.getInt("modifier", 0).byteValue();
        byte k = call.getInt("keyCode", 0).byteValue();
        hidDevice.sendReport(connectedHost, 1, new byte[] { m, 0, k, 0, 0, 0, 0, 0 });
        hidDevice.sendReport(connectedHost, 1, new byte[] { 0, 0, 0, 0, 0, 0, 0, 0 });
        call.resolve();
    }
}
