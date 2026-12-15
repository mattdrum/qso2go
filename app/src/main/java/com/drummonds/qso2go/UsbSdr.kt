// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlin.math.roundToLong

data class UsbSdrKnown(val vendorId: Int, val productId: Int, val kind: Int)

internal val knownRtlSdrIds: List<Pair<Int, Int>> = listOf(
    0x0bda to 0x2832,
    0x0bda to 0x2838,
    0x0413 to 0x6680,
    0x0413 to 0x6f0f,
    0x0458 to 0x707f,
    0x0ccd to 0x00a9,
    0x0ccd to 0x00b3,
    0x0ccd to 0x00b4,
    0x0ccd to 0x00b5,
    0x0ccd to 0x00b7,
    0x0ccd to 0x00b8,
    0x0ccd to 0x00b9,
    0x0ccd to 0x00c0,
    0x0ccd to 0x00c6,
    0x0ccd to 0x00d3,
    0x0ccd to 0x00d7,
    0x0ccd to 0x00e0,
    0x1554 to 0x5020,
    0x15f4 to 0x0131,
    0x15f4 to 0x0133,
    0x185b to 0x0620,
    0x185b to 0x0650,
    0x185b to 0x0680,
    0x1b80 to 0xd393,
    0x1b80 to 0xd394,
    0x1b80 to 0xd395,
    0x1b80 to 0xd397,
    0x1b80 to 0xd398,
    0x1b80 to 0xd39d,
    0x1b80 to 0xd3a4,
    0x1b80 to 0xd3a8,
    0x1b80 to 0xd3af,
    0x1b80 to 0xd3b0,
    0x1d19 to 0x1101,
    0x1d19 to 0x1102,
    0x1d19 to 0x1103,
    0x1d19 to 0x1104,
    0x1f4d to 0xa803,
    0x1f4d to 0xb803,
    0x1f4d to 0xc803,
    0x1f4d to 0xd286,
    0x1f4d to 0xd803,
)

internal fun usbSdrKindFor(vendorId: Int, productId: Int): Int? =
    if ((vendorId to productId) in knownRtlSdrIds) UsbSdrNative.KIND_RTLSDR else null

const val HAM_IT_UP_OFFSET_MHZ = 125.0
const val USB_SDR_IF_OFFSET_HZ = 200_000L

data class UsbSdrTuning(val hardwareCenterHz: Long, val shiftHz: Double)

internal fun usbSdrTuning(dialHz: Long, upconverterMHz: Double) = UsbSdrTuning(
    hardwareCenterHz = dialHz + (upconverterMHz * 1e6).roundToLong() - USB_SDR_IF_OFFSET_HZ,
    shiftHz = USB_SDR_IF_OFFSET_HZ.toDouble(),
)

internal fun parseUpconverterMHz(text: String): Double? =
    if (text.isBlank()) 0.0 else text.trim().toDoubleOrNull()?.takeIf { it in -10000.0..10000.0 }

private const val USB_PERMISSION = "com.drummonds.qso2go.USB_PERMISSION"

class UsbSdrController(private val context: Context) {
    class Opened(val connection: UsbDeviceConnection, val handle: Long, val name: String)

    private val manager = context.getSystemService(UsbManager::class.java)
    private var permissionReceiver: BroadcastReceiver? = null
    private var requestId = 0
    var lastError: String = ""
        private set

    fun findDevice(): UsbDevice? = manager?.deviceList?.values?.firstOrNull {
        usbSdrKindFor(it.vendorId, it.productId) != null
    }

    fun cancelPermissionRequest() {
        permissionReceiver?.let { context.unregisterReceiver(it) }
        permissionReceiver = null
    }

    fun requestPermission(device: UsbDevice, onResult: (Boolean) -> Unit) {
        cancelPermissionRequest()
        val usb = manager ?: return onResult(false)
        if (usb.hasPermission(device)) return onResult(true)

        val id = ++requestId
        val intent = Intent(USB_PERMISSION).setPackage(context.packageName).putExtra("requestId", id)
        val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
        val pending = PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or mutable)
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                if (permissionReceiver !== this || intent.getIntExtra("requestId", -1) != id) return
                cancelPermissionRequest()
                onResult(intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false) && usb.hasPermission(device))
            }
        }
        ContextCompat.registerReceiver(context, receiver, IntentFilter(USB_PERMISSION), ContextCompat.RECEIVER_NOT_EXPORTED)
        permissionReceiver = receiver
        try {
            usb.requestPermission(device, pending)
        } catch (_: SecurityException) {
            cancelPermissionRequest()
            onResult(false)
        }
    }

    fun open(device: UsbDevice): Opened? {
        if (!UsbSdrNative.available) {
            lastError = context.getString(R.string.status_usb_unavailable)
            return null
        }
        lastError = context.getString(R.string.status_usb_missing)
        val kind = usbSdrKindFor(device.vendorId, device.productId) ?: return null
        val connection = try {
            manager?.openDevice(device)
        } catch (_: SecurityException) {
            lastError = context.getString(R.string.status_usb_denied)
            null
        } ?: return null
        val handle = UsbSdrNative.open(kind, connection.fileDescriptor)
        if (handle <= 0) {
            lastError = UsbSdrNative.lastError()
            connection.close()
            return null
        }
        lastError = ""
        return Opened(connection, handle, UsbSdrNative.deviceName(handle))
    }

    fun close(opened: Opened) {
        try {
            UsbSdrNative.close(opened.handle)
        } finally {
            opened.connection.close()
        }
    }
}
