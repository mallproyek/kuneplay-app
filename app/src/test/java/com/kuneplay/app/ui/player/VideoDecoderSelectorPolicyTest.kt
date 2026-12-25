package com.kuneplay.app.ui.player

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VideoDecoderSelectorPolicyTest {

    private data class FakeCodec(
        val name: String,
        val softwareOnly: Boolean,
        val hardwareAccelerated: Boolean
    )

    @Test
    fun fromPreferenceParsesAllAliasesAndFallsBackToHardwareFlag() {
        assertEquals(VideoDecoderMode.SOFTWARE, VideoDecoderMode.fromPreference("SOFTWARE"))
        assertEquals(VideoDecoderMode.SOFTWARE, VideoDecoderMode.fromPreference("sw"))
        assertEquals(VideoDecoderMode.HARDWARE, VideoDecoderMode.fromPreference("HARDWARE"))
        assertEquals(VideoDecoderMode.HARDWARE, VideoDecoderMode.fromPreference("hw"))
        assertEquals(VideoDecoderMode.AUTO, VideoDecoderMode.fromPreference("auto"))
        assertEquals(VideoDecoderMode.AUTO, VideoDecoderMode.fromPreference(null, hardwareAccelFallback = true))
        assertEquals(VideoDecoderMode.SOFTWARE, VideoDecoderMode.fromPreference(null, hardwareAccelFallback = false))
    }

    @Test
    fun softwareModePrioritizesSoftwareCodecsWhilePreservingHardwareFallback() {
        val candidates = listOf(
            FakeCodec("c2.qti.hevc.decoder", softwareOnly = false, hardwareAccelerated = true),
            FakeCodec("c2.mtk.hevc.decoder", softwareOnly = false, hardwareAccelerated = true),
            FakeCodec("c2.android.hevc.decoder", softwareOnly = true, hardwareAccelerated = false),
            FakeCodec("OMX.google.hevc.decoder", softwareOnly = true, hardwareAccelerated = false)
        )

        val ordered = VideoDecoderSelectorPolicy.orderVideoCodecs(
            candidates = candidates,
            mode = VideoDecoderMode.SOFTWARE,
            isSoftware = { VideoDecoderSelectorPolicy.isSoftwareCodec(it.name, it.softwareOnly, it.hardwareAccelerated) }
        )

        assertEquals(
            listOf(
                "c2.android.hevc.decoder",
                "OMX.google.hevc.decoder",
                "c2.qti.hevc.decoder",
                "c2.mtk.hevc.decoder"
            ),
            ordered.map { it.name }
        )
    }

    @Test
    fun hardwareAndAutoModesPrioritizeHardwareCodecsFirst() {
        val candidates = listOf(
            FakeCodec("c2.android.avc.decoder", softwareOnly = true, hardwareAccelerated = false),
            FakeCodec("c2.qti.avc.decoder", softwareOnly = false, hardwareAccelerated = true),
            FakeCodec("OMX.google.h264.decoder", softwareOnly = true, hardwareAccelerated = false)
        )

        val hwOrdered = VideoDecoderSelectorPolicy.orderVideoCodecs(
            candidates = candidates,
            mode = VideoDecoderMode.HARDWARE,
            isSoftware = { VideoDecoderSelectorPolicy.isSoftwareCodec(it.name, it.softwareOnly, it.hardwareAccelerated) }
        )
        val autoOrdered = VideoDecoderSelectorPolicy.orderVideoCodecs(
            candidates = candidates,
            mode = VideoDecoderMode.AUTO,
            isSoftware = { VideoDecoderSelectorPolicy.isSoftwareCodec(it.name, it.softwareOnly, it.hardwareAccelerated) }
        )

        val expected = listOf("c2.qti.avc.decoder", "c2.android.avc.decoder", "OMX.google.h264.decoder")
        assertEquals(expected, hwOrdered.map { it.name })
        assertEquals(expected, autoOrdered.map { it.name })
    }

    @Test
    fun classifiesCodecNamesAndFormatsActiveDecoderLabel() {
        assertTrue(VideoDecoderSelectorPolicy.isSoftwareCodecName("c2.android.av1.decoder"))
        assertTrue(VideoDecoderSelectorPolicy.isSoftwareCodecName("OMX.google.h264.decoder"))
        assertFalse(VideoDecoderSelectorPolicy.isSoftwareCodecName("c2.qti.avc.decoder"))

        assertEquals("SW · c2.android.hevc.decoder", VideoDecoderSelectorPolicy.describeActiveDecoder("c2.android.hevc.decoder"))
        assertEquals("HW · c2.qti.hevc.decoder", VideoDecoderSelectorPolicy.describeActiveDecoder("c2.qti.hevc.decoder"))
        assertNull(VideoDecoderSelectorPolicy.describeActiveDecoder("   "))
    }
}
