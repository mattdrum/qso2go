// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

data class UsbDemodRequest(val mode: UsbDemodMode, val bandwidthHz: Int, val cwPitchHz: Int)

interface UsbDemodPort {
    fun setDemod(mode: Int, bandwidthHz: Int, cwPitchHz: Int, offsetHz: Double): Int
    fun setDemodSink(sink: UsbSdrDemodSink?): Int
}

class NativeUsbDemodPort(private val handle: Long) : UsbDemodPort {
    override fun setDemod(mode: Int, bandwidthHz: Int, cwPitchHz: Int, offsetHz: Double) =
        UsbSdrNative.setDemod(handle, mode, bandwidthHz, cwPitchHz, offsetHz)

    override fun setDemodSink(sink: UsbSdrDemodSink?) = UsbSdrNative.setDemodSink(handle, sink)
}

// Control calls run on the UI thread. Native audio callbacks never access the port.
class UsbListenBridge(private val controller: ListenController) : UsbSdrDemodSink {
    private var port: UsbDemodPort? = null

    fun attach(port: UsbDemodPort) {
        detach()
        this.port = port
        controller.refreshUsbDemod()
    }

    fun detach() {
        val old = port ?: return
        runCatching { old.setDemodSink(null) }
        runCatching { old.setDemod(-1, 0, 0, 0.0) }
        port = null
    }

    fun apply(request: UsbDemodRequest?) {
        val receiver = port ?: return
        if (request == null) {
            receiver.setDemod(-1, 0, 0, 0.0)
            receiver.setDemodSink(null)
        } else {
            receiver.setDemodSink(this)
            // Native tuning already includes the shift from hardware center to dial.
            receiver.setDemod(request.mode.nativeId, request.bandwidthHz, request.cwPitchHz, 0.0)
        }
    }

    override fun onDemodAudio(pcm: ShortArray) = controller.feedDemod(pcm, pcm.size)
}
