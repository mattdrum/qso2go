// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

data class UsbReceiver(
    val device: UsbDevice, val kind: String, val serial: String, val permitted: Boolean,
    val key: String, val info: UsbSdrInfo?,
) {
    val vendorId get() = device.vendorId
    val productId get() = device.productId
    val path get() = device.deviceName
    val model get() = info?.model ?: when (productId) {
        0x2500 -> "SDRplay RSP1 / MSi2500"
        0x3000 -> "SDRplay RSP1A"
        0x3010 -> "SDRplay RSP2"
        0x3020 -> "SDRplay RSPduo"
        0x3030 -> "SDRplay RSPdx"
        0x3040 -> "SDRplay nRSP-ST"
        0x3050 -> "SDRplay RSP1B"
        0x3060 -> "SDRplay RSPdx-R2"
        else -> "RTL2832U (%04x:%04x)".format(vendorId, productId)
    }
    val label get() = listOf(model, serial, if (key == "$kind:$path") path else "")
        .filter(String::isNotBlank).joinToString(" · ")
}

data class UsbProfile(val key: String, val info: UsbSdrInfo, val settings: UsbDeviceSettings)

internal class UsbProfiles(context: Context) {
    private val prefs = context.getSharedPreferences("usbReceivers", Context.MODE_PRIVATE)
    // Once a collision is known, keep using paths for those serials even
    // after one twin is unplugged. The remaining radio must keep its own bias setting.
    private val duplicates = prefs.getStringSet("duplicates", emptySet()).orEmpty().toMutableSet()
    private val opened = mutableMapOf<String, UsbSdrInfo>()
    var devices by mutableStateOf(emptyList<UsbReceiver>())
        private set
    var selected by mutableStateOf<UsbReceiver?>(null)
        private set
    var profile by mutableStateOf<UsbProfile?>(null)
        private set

    private fun cached(key: String) = prefs.getString("info.$key", null)?.let {
        runCatching { UsbSdrInfo.parse(it) }.getOrNull()
    }

    fun list(manager: UsbManager?): List<UsbReceiver> {
        if (manager == null) return emptyList()
        val attached = manager.deviceList.values.sortedBy { it.deviceName }.mapNotNull { device ->
            val kind = when (usbSdrKindFor(device.vendorId, device.productId)) {
                UsbSdrNative.KIND_RTLSDR -> "rtl"
                UsbSdrNative.KIND_SDRPLAY -> "sdrplay"
                else -> return@mapNotNull null
            }
            val permitted = manager.hasPermission(device)
            val info = opened[device.deviceName].takeIf { permitted }
            val serial = if (!permitted) "" else info?.serial ?: runCatching { device.serialNumber }.getOrNull().orEmpty().trim()
            UsbReceiver(device, kind, serial, permitted, "", info)
        }
        return attached.map { item ->
            val serials = attached.filter { it.kind == item.kind }.map { it.serial }
            val serialKey = "${item.kind}:${item.serial}"
            if (item.serial.isNotEmpty() && serials.count { it == item.serial } > 1 && duplicates.add(serialKey)) {
                prefs.edit().putStringSet("duplicates", duplicates.toSet()).apply()
            }
            val key = usbDeviceKey(item.kind, if (serialKey in duplicates) "" else item.serial, item.path, serials)
            item.copy(key = key, info = item.info ?: if (item.permitted) cached(key) else null)
        }
    }

    fun refresh(manager: UsbManager?, removed: String? = null) {
        if (removed != null) opened.remove(removed)
        val previous = selected
        val next = list(manager).filterNot { it.path == removed }
        opened.keys.retainAll(next.map { it.path }.toSet())
        // A second permission grant can reveal two identical factory serials.
        // Keep the first receiver's edits on its path, never copy them to its twin.
        for (item in next) {
            val old = devices.find { it.path == item.path && it.serial == item.serial } ?: continue
            if (old.key != item.key && old.info != null && !prefs.contains(item.key)) {
                prefs.edit().putString(item.key, prefs.getString(old.key, null))
                    .putString("info.${item.key}", prefs.getString("info.${old.key}", null)).apply()
            }
        }
        devices = next
        val remembered = prefs.getString("selected", null)
        val choice = next.find { it.path == previous?.path } ?: next.find { it.key == remembered }
        if (choice != null) select(choice)
        else {
            selected = null
            profile = remembered?.let { key -> cached(key)?.let { load(key, it) } }
        }
    }

    private fun load(key: String, info: UsbSdrInfo): UsbProfile {
        val saved = prefs.getString(key, null)?.let(UsbDeviceSettings::decode) ?: UsbDeviceSettings()
        return UsbProfile(key, info, saved.forDevice(info))
    }

    fun select(item: UsbReceiver) {
        selected = item
        prefs.edit().putString("selected", item.key).apply()
        profile = item.info?.let { load(item.key, it) }
    }

    fun connected(manager: UsbManager?, path: String, info: UsbSdrInfo, json: String, legacy: AppSettings): UsbDeviceSettings? {
        opened[path] = info
        refresh(manager)
        val item = devices.find { it.path == path && it.permitted } ?: return null
        val edit = prefs.edit().putString("info.${item.key}", json)
        if (!prefs.getBoolean("migrated", false)) {
            edit.putBoolean("migrated", true).putString(item.key, legacy.migrateUsb().forDevice(info).encode())
        }
        edit.apply()
        select(item)
        return profile?.settings
    }

    fun update(settings: UsbDeviceSettings) {
        val current = profile ?: return
        prefs.edit().putString(current.key, settings.encode()).apply()
        profile = current.copy(settings = settings)
    }
}

private fun Boolean.int() = if (this) 1 else 0

// Keep restart-only values frozen for every retune of this session.
internal fun UsbSdrController.Opened.configure(): Boolean = with(settings) {
    fun option(control: Control, value: Int) = control.name !in info.capabilities ||
        UsbSdrNative.setOption(handle, control.name, value.toDouble()) == 0
    option(Control.sampleRate, sampleRate) &&
        option(Control.ifMode, ifMode) && option(Control.ifBandwidth, ifBandwidth) &&
        UsbSdrNative.configure(handle, gainTenthsDb, ppm, biasTee, directSampling, if (hiZ) 0 else antenna) >= 0 &&
        option(Control.digitalAgc, digitalAgc.int()) &&
        (!offsetTuning || option(Control.offsetTuning, 1)) &&
        option(Control.notchBroadcast, notchBroadcast.int()) && option(Control.notchDab, notchDab.int()) &&
        UsbSdrNative.setCorrection(handle, dcRemoval, iqBalance) == 0
}

// Hi-Z is refused at the high initial LO. Select it after tuning to the requested band.
internal fun UsbSdrController.Opened.afterTune(): Boolean =
    (!settings.hiZ || UsbSdrNative.setOption(handle, "hiZ", 1.0) == 0) && stages(settings)

private fun UsbSdrController.Opened.stages(values: UsbDeviceSettings): Boolean = with(values) {
    gainTenthsDb == -1 ||
        ((lnaState == -1 || UsbSdrNative.setOption(handle, "lnaState", lnaState.toDouble()) == 0) &&
            (ifGain == -1 || UsbSdrNative.setOption(handle, "ifGain", ifGain.toDouble()) == 0))
}

internal fun UsbSdrController.Opened.applyLive(old: UsbDeviceSettings, next: UsbDeviceSettings): Boolean {
    fun change(control: Control, before: Int, after: Int) = before == after ||
        UsbSdrNative.setOption(handle, control.name, after.toDouble()) == 0
    val gainChanged = old.gainTenthsDb != next.gainTenthsDb || old.lnaState != next.lnaState || old.ifGain != next.ifGain
    return (!gainChanged || (UsbSdrNative.setOption(handle, "tunerGain", next.gainTenthsDb.toDouble()) == 0 && stages(next))) &&
        change(Control.digitalAgc, old.digitalAgc.int(), next.digitalAgc.int()) &&
        change(Control.biasTee, old.biasTee.int(), next.biasTee.int()) &&
        change(Control.notchBroadcast, old.notchBroadcast.int(), next.notchBroadcast.int()) &&
        change(Control.notchDab, old.notchDab.int(), next.notchDab.int()) &&
        ((old.dcRemoval == next.dcRemoval && old.iqBalance == next.iqBalance) ||
            UsbSdrNative.setCorrection(handle, next.dcRemoval, next.iqBalance) == 0)
}
