// SPDX-License-Identifier: GPL-3.0-or-later
package com.drummonds.qso2go

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.drummonds.qso2go.listen.ListenMode
import com.drummonds.qso2go.listen.ListenMode.*
import com.drummonds.qso2go.listen.ListenSourceKind
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.math.*
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UsbListenPipelineTest {
    private val buildDir by lazy {
        val root = generateSequence(File("").canonicalFile) { it.parentFile }
            .first { it.resolve("tests/sdr/host_jni/host_source.c").isFile }
        val dir = root.resolve("build/host-jni").apply { mkdirs() }
        val include = listOfNotNull(System.getProperty("java.home"), System.getenv("JAVA_HOME"))
            .map { File(it, "include") }
            .firstOrNull { it.resolve("jni.h").isFile && it.resolve("linux/jni_md.h").isFile }
        assumeTrue("Linux JDK headers (jni.h and jni_md.h) required", include != null)
        assumeTrue("cc required for host JNI", runCatching {
            ProcessBuilder("cc", "--version").start().waitFor() == 0
        }.getOrDefault(false))
        val lib = File.createTempFile("libusb-listen-", ".so", dir).apply { deleteOnExit() }
        val host = "tests/sdr/host_jni"
        val sdr = "app/src/main/cpp/sdr"
        val compiler = ProcessBuilder(
            "cc", "-shared", "-fPIC", "-O2", "-std=gnu11",
            // OpenJDK declares AttachCurrentThread with void** where Android uses JNIEnv**.
            "-Wno-error=incompatible-pointer-types",
            "-I$include", "-I$include/linux", "-I$host/stubs", "-I$sdr",
            "$host/host_source.c", "$sdr/iq_correct.c", "$sdr/iq_description.c", "$sdr/iq_ddc.c", "$sdr/iq_demod.c", "$sdr/usb_sdr_jni.c",
            "-Wl,-z,defs", "-lm", "-lpthread", "-o", lib.absolutePath,
        ).directory(root).redirectErrorStream(true).start()
        val log = compiler.inputStream.bufferedReader().use { it.readText() }
        assertEquals(log, 0, compiler.waitFor())
        System.load(lib.absolutePath)
        dir
    }

    private fun generate(file: File, rate: Int, mode: ListenMode, offset: Int, tone: Int) {
        // All frequencies are multiples of 200 Hz. Repeat a phase-continuous 5 ms block.
        val block = ByteBuffer.allocate(rate / 200 * 8).order(ByteOrder.nativeOrder())
        val deviation = when (mode) {
            NFM -> 2500.0
            WFM -> 75000.0
            else -> 0.0
        }
        repeat(rate / 200) { k ->
            val t = 2 * PI * k / rate
            val phase = (200000 + offset) * t + deviation / tone * sin(tone * t)
            val amp = if (mode == AM) 0.3 * (1 + 0.5 * cos(tone * t)) else 0.3
            block.putFloat((amp * cos(phase)).toFloat())
            block.putFloat((amp * sin(phase)).toFloat())
        }
        file.outputStream().use { out -> repeat(300) { out.write(block.array()) } }
    }

    private class Recording : ListenSink {
        val samples = ShortArray(72000)
        var count = 0
        val rates = mutableSetOf<Int>()

        override fun write(pcm: ShortArray, n: Int, sampleRate: Int) {
            rates.add(sampleRate)
            count += n
            if (count <= samples.size) pcm.copyInto(samples, count - n, 0, n)
        }
        override fun stop() {}
        override fun release() {}
    }

    private fun stream(handle: Long) {
        val done = CountDownLatch(1)
        var decoded = 0
        var end = ""
        val decoder = object : UsbSdrSink {
            override fun onAudio(pcm: ShortArray) { decoded += pcm.size }
            override fun onStopped(reason: String) {
                end = reason
                done.countDown()
            }
        }
        assertEquals(0, UsbSdrNative.start(handle, decoder))
        assertTrue("Timed out waiting for IQ reader", done.await(20, TimeUnit.SECONDS))
        UsbSdrNative.stop(handle)
        assertEquals("end of file", end)
        assertEquals("12 kHz decoder samples", 18000.0, decoded.toDouble(), 1800.0)
    }

    private fun capture(mode: ListenMode, offset: Int, tone: Int, muted: Boolean): ShortArray {
        val rate = if (mode == WFM) 768000 else 1536000
        val file = File.createTempFile("iq-", ".cf32", buildDir)
        val recording = Recording()
        val context = ApplicationProvider.getApplicationContext<Context>()
        val controller = ListenController(context, recording)
        val bridge = UsbListenBridge(controller)
        controller.onUsbDemod = bridge::apply
        var handle = 0L
        try {
            generate(file, rate, mode, offset, tone)
            HostIqFeed.load(file.absolutePath, rate)
            handle = UsbSdrNative.open(UsbSdrNative.KIND_RTLSDR, 0)
            assertTrue(UsbSdrNative.lastError(), handle > 0)
            assertEquals(0, UsbSdrNative.configure(handle, -1, 0, false, 0, 0))
            assertEquals(0, UsbSdrNative.tune(handle, 13_874_000L, 200000.0))
            bridge.attach(NativeUsbDemodPort(handle))
            controller.source = ListenSourceKind.USB_IQ
            controller.enabled = true
            controller.mode = mode
            controller.cwWidth = 250
            controller.volume = 0.7f
            controller.mute = muted
            stream(handle)
            assertEquals(setOf(48000), recording.rates)
            assertEquals("$mode listen samples", 72000, recording.count)
            controller.enabled = false
            // Replay the entire file with only the decoder running.
            stream(handle)
            assertEquals("$mode audio after disable", 72000, recording.count)
            return recording.samples
        } finally {
            bridge.detach()
            if (handle > 0) UsbSdrNative.close(handle)
            controller.release()
            file.delete()
        }
    }

    // Goertzel over the last 200 ms gives 5 Hz bins across the full audio band.
    private fun peak(pcm: ShortArray): Int = (0..24000 step 5).maxBy { hz ->
        val c = 2 * cos(2 * PI * hz / 48000)
        var a = 0.0
        var b = 0.0
        for (i in pcm.size - 9600 until pcm.size) {
            val next = pcm[i] + c * a - b
            b = a
            a = next
        }
        a * a + b * b - c * a * b
    }

    private fun measure(mode: ListenMode, offset: Int = 0, tone: Int = 1000, reject: Boolean = false): Double {
        val pcm = capture(mode, offset, tone, muted = false)
        val rms = sqrt((pcm.size - 48000 until pcm.size).sumOf { pcm[it].toDouble().pow(2) } / 48000)
        if (!reject) {
            assertTrue("$mode RMS $rms", rms > 100)
            assertEquals("$mode peak", tone.toDouble(), peak(pcm).toDouble(), 5.0)
        }
        return rms
    }

    @Test fun nativeAudioAndParallelDecoder() {
        for ((mode, offset) in listOf(USB to 1000, LSB to -1000)) {
            val pass = measure(mode, offset)
            val mirror = measure(mode, -offset, reject = true)
            assertTrue("$mode mirror RMS $mirror vs $pass", mirror <= pass * 10.0.pow(-1.5))
        }
        measure(AM)
        measure(NFM)
        val attenuation = 20 * log10(measure(WFM) / measure(WFM, tone = 10000))
        assertTrue("WFM de-emphasis $attenuation dB", attenuation in 10.0..17.0)

        // Native CW centers the filter on the dial and adds the sidetone afterwards.
        val cw = measure(CW, tone = 600)
        assertTrue(measure(CW, offset = 600, reject = true) <= cw * 10.0.pow(-1.5))
        val muted = capture(USB, 1000, 1000, muted = true)
        assertTrue("Mute after the 10 ms gain ramp", (480 until muted.size).all { muted[it].toInt() == 0 })
    }
}
