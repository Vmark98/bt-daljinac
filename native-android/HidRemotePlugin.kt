package com.btdaljinac.app

import android.annotation.SuppressLint
import android.bluetooth.*
import android.content.Context
import android.os.Build
import com.getcapacitor.JSObject
import com.getcapacitor.Plugin
import com.getcapacitor.PluginCall
import com.getcapacitor.PluginMethod
import com.getcapacitor.annotation.CapacitorPlugin
import java.util.concurrent.Executors

@CapacitorPlugin(name = "HidRemote")
class HidRemotePlugin : Plugin() {

    private var hidDevice: BluetoothHidDevice? = null
    private var connectedHost: BluetoothDevice? = null
    private val executor = Executors.newSingleThreadExecutor()

    // Report ID 1: Tastatura (8 bajtova) | Report ID 2: Mis (4 bajta) | Report ID 4: Mediji (2 bajta)
    private val hidDescriptor = byteArrayOf(
        // Keyboard (ID 1)
        0x05.toByte(), 0x01.toByte(), 0x09.toByte(), 0x06.toByte(),
        0xA1.toByte(), 0x01.toByte(), 0x85.toByte(), 0x01.toByte(),
        0x05.toByte(), 0x07.toByte(), 0x19.toByte(), 0xE0.toByte(),
        0x29.toByte(), 0xE7.toByte(), 0x15.toByte(), 0x00.toByte(),
        0x25.toByte(), 0x01.toByte(), 0x75.toByte(), 0x01.toByte(),
        0x95.toByte(), 0x08.toByte(), 0x81.toByte(), 0x02.toByte(),
        0x95.toByte(), 0x01.toByte(), 0x75.toByte(), 0x08.toByte(),
        0x81.toByte(), 0x03.toByte(), 0x95.toByte(), 0x06.toByte(),
        0x75.toByte(), 0x08.toByte(), 0x15.toByte(), 0x00.toByte(),
        0x25.toByte(), 0x65.toByte(), 0x05.toByte(), 0x07.toByte(),
        0x19.toByte(), 0x00.toByte(), 0x29.toByte(), 0x65.toByte(),
        0x81.toByte(), 0x00.toByte(), 0xC0.toByte(),
        // Mouse (ID 2)
        0x05.toByte(), 0x01.toByte(), 0x09.toByte(), 0x02.toByte(),
        0xA1.toByte(), 0x01.toByte(), 0x85.toByte(), 0x02.toByte(),
        0x09.toByte(), 0x01.toByte(), 0xA1.toByte(), 0x00.toByte(),
        0x05.toByte(), 0x09.toByte(), 0x19.toByte(), 0x01.toByte(),
        0x29.toByte(), 0x03.toByte(), 0x15.toByte(), 0x00.toByte(),
        0x25.toByte(), 0x01.toByte(), 0x95.toByte(), 0x03.toByte(),
        0x75.toByte(), 0x01.toByte(), 0x81.toByte(), 0x02.toByte(),
        0x95.toByte(), 0x01.toByte(), 0x75.toByte(), 0x05.toByte(),
        0x81.toByte(), 0x03.toByte(), 0x05.toByte(), 0x01.toByte(),
        0x09.toByte(), 0x30.toByte(), 0x09.toByte(), 0x31.toByte(),
        0x09.toByte(), 0x38.toByte(), 0x15.toByte(), 0x81.toByte(),
        0x25.toByte(), 0x7F.toByte(), 0x75.toByte(), 0x08.toByte(),
        0x95.toByte(), 0x03.toByte(), 0x81.toByte(), 0x06.toByte(),
        0xC0.toByte(), 0xC0.toByte(),
        // Consumer Control (ID 4)
        0x05.toByte(), 0x0C.toByte(), 0x09.toByte(), 0x01.toByte(),
        0xA1.toByte(), 0x01.toByte(), 0x85.toByte(), 0x04.toByte(),
        0x15.toByte(), 0x00.toByte(), 0x26.toByte(), 0xFF.toByte(),
        0x03.toByte(), 0x19.toByte(), 0x00.toByte(), 0x2A.toByte(),
        0xFF.toByte(), 0x03.toByte(), 0x75.toByte(), 0x10.toByte(),
        0x95.toByte(), 0x01.toByte(), 0x81.toByte(), 0x00.toByte(),
        0xC0.toByte()
    )

    private val callback = object : BluetoothHidDevice.Callback() {
        override fun onConnectionStateChanged(device: BluetoothDevice, state: Int) {
            if (state == BluetoothProfile.STATE_CONNECTED) {
                connectedHost = device
                notifyListeners("connectionState", JSObject().put("connected", true).put("address", device.address))
            } else if (state == BluetoothProfile.STATE_DISCONNECTED) {
                connectedHost = null
                notifyListeners("connectionState", JSObject().put("connected", false))
            }
        }
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    fun startHid(call: PluginCall) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            call.reject("Potreban je Android 9 ili noviji.")
            return
        }
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val adapter = manager.adapter ?: run {
            call.reject("Bluetooth nije dostupan.")
            return
        }
        adapter.getProfileProxy(context, object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                val hid = proxy as BluetoothHidDevice
                hidDevice = hid
                val sdp = BluetoothHidDeviceAppSdpSettings(
                    "BT Daljinac",
                    "Daljinski upravljac",
                    "BTDaljinac",
                    BluetoothHidDevice.SUBCLASS1_COMBO,
                    hidDescriptor
                )
                hid.registerApp(sdp, null, null, executor, callback)
                call.resolve(JSObject().put("ready", true))
            }

            override fun onServiceDisconnected(profile: Int) {
                hidDevice = null
            }
        }, BluetoothProfile.HID_DEVICE)
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    fun connect(call: PluginCall) {
        val address = call.getString("address") ?: return call.reject("Nedostaje Bluetooth adresa.")
        val manager = context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
        val device = manager.adapter?.getRemoteDevice(address) ?: return call.reject("Uredjaj nije pronadjen.")
        val ok = hidDevice?.connect(device) ?: false
        call.resolve(JSObject().put("connecting", ok))
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    fun sendMouse(call: PluginCall) {
        val host = connectedHost ?: return call.reject("Nije povezano.")
        val buttons = (call.getInt("buttons") ?: 0).toByte()
        val dx = (call.getInt("dx") ?: 0).coerceIn(-127, 127).toByte()
        val dy = (call.getInt("dy") ?: 0).coerceIn(-127, 127).toByte()
        val wheel = (call.getInt("wheel") ?: 0).coerceIn(-127, 127).toByte()
        hidDevice?.sendReport(host, 2, byteArrayOf(buttons, dx, dy, wheel))
        call.resolve()
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    fun sendMedia(call: PluginCall) {
        val host = connectedHost ?: return call.reject("Nije povezano.")
        // Npr: playPause = 0x00CD, volUp = 0x00E9, volDown = 0x00EA, mute = 0x00E2
        val code = call.getInt("code") ?: 0
        val lo = (code and 0xFF).toByte()
        val hi = ((code shr 8) and 0xFF).toByte()
        hidDevice?.sendReport(host, 4, byteArrayOf(lo, hi))
        hidDevice?.sendReport(host, 4, byteArrayOf(0x00, 0x00))
        call.resolve()
    }

    @SuppressLint("MissingPermission")
    @PluginMethod
    fun sendKey(call: PluginCall) {
        val host = connectedHost ?: return call.reject("Nije povezano.")
        val modifier = (call.getInt("modifier") ?: 0).toByte()
        val keyCode = (call.getInt("keyCode") ?: 0).toByte()
        hidDevice?.sendReport(host, 1, byteArrayOf(modifier, 0x00, keyCode, 0x00, 0x00, 0x00, 0x00, 0x00))
        hidDevice?.sendReport(host, 1, byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
        call.resolve()
    }
}
