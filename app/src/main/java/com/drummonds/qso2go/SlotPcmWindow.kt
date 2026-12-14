// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

/** Two-period sliding windows. Each new period advances by one period of PCM.
 * No receiver/transport timestamp is available, so callback time never locates audio.
 * After warmup, every complete one-period frame lies wholly in a window, whatever
 * the fixed network delay or callback scheduling. Short disconnects must reset us.
 */
data class CapturedPcmSlot(val slotId: Long, val pcm: ShortArray)

class SlotPcmWindow(private val periodMs: Long, private val sampleRate: Int = 12_000) {
    init {
        require(periodMs in 1_000L..30_000L && sampleRate == 12_000)
    }
    private val stride = (periodMs * sampleRate / 1000).toInt()
    private val ring = ShortArray(stride * 2)
    private var written = 0L
    private var nextEmission = ring.size.toLong()

    fun reset() {
        written = 0
        nextEmission = ring.size.toLong()
    }

    /** slotId is an emission sequence, NOT a UTC slot or audio timestamp. */
    fun push(pcm12k: ShortArray): List<CapturedPcmSlot> {
        val ready = ArrayList<CapturedPcmSlot>()
        for (sample in pcm12k) {
            ring[(written % ring.size).toInt()] = sample
            written++
            if (written == nextEmission) {
                val data = ShortArray(ring.size)
                for (i in data.indices) data[i] = ring[((written + i) % ring.size).toInt()]
                ready.add(CapturedPcmSlot(written / stride - 2, data))
                nextEmission += stride
            }
        }
        return ready
    }
}
