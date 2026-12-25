package com.kuneplay.app.ui.player

import android.app.Application
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.TrackGroup
import androidx.media3.common.Tracks
import com.google.common.collect.ImmutableList
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AdaptiveStreamQualitySelectionTest {

    private lateinit var application: Application
    private lateinit var viewModel: PlayerViewModel

    @Before
    fun setUp() {
        com.kuneplay.app.core.network.BandwidthEstimator.Default.resetForTesting()
        application = RuntimeEnvironment.getApplication()
        viewModel = PlayerViewModel(application)
    }

    @Test
    fun testResolveTrackHeight_fromExplicitHeight() {
        val format = Format.Builder()
            .setHeight(1080)
            .setWidth(1920)
            .build()
        val resolved = viewModel.resolveTrackHeight(format, 0)
        assertEquals(1080, resolved)
    }

    @Test
    fun testResolveTrackHeight_fromStandardWidthsWhenHeightMissing() {
        val w4k = Format.Builder().setWidth(3840).build()
        assertEquals(2160, viewModel.resolveTrackHeight(w4k, 0))

        val w2k = Format.Builder().setWidth(2560).build()
        assertEquals(1440, viewModel.resolveTrackHeight(w2k, 0))

        val wFhd = Format.Builder().setWidth(1920).build()
        assertEquals(1080, viewModel.resolveTrackHeight(wFhd, 0))

        val wHd = Format.Builder().setWidth(1280).build()
        assertEquals(720, viewModel.resolveTrackHeight(wHd, 0))

        val wSd = Format.Builder().setWidth(854).build()
        assertEquals(480, viewModel.resolveTrackHeight(wSd, 0))
    }

    @Test
    fun testResolveTrackHeight_fromLabelOrId() {
        val formatWithLabel = Format.Builder()
            .setLabel("1080p High Bitrate")
            .build()
        assertEquals(1080, viewModel.resolveTrackHeight(formatWithLabel, 0))

        val formatWithId = Format.Builder()
            .setId("stream_720p")
            .build()
        assertEquals(720, viewModel.resolveTrackHeight(formatWithId, 0))
    }

    @Test
    fun testSelectServer_resetsSelectedQualityToAuto() {
        val targetQuality = VideoQualityOption(
            id = "video_0_2",
            label = "1080p (5.0 Mbps)",
            height = 1080,
            bitrate = 5_000_000,
            groupIndex = 0,
            trackIndex = 2
        )
        viewModel.selectQuality(targetQuality)
        assertEquals("video_0_2", viewModel.uiState.value.selectedQuality.id)

        val newServer = ServerSourceOption(
            id = "srv_2",
            serverName = "Server 2",
            resolutionLabel = "1080p",
            streamSource = com.kuneplay.app.core.model.StreamSource(url = "https://cdn.example.com/stream2.m3u8")
        )
        viewModel.selectServer(newServer, isUserExplicit = true)

        // Verifies selectedQuality was reset to Auto on server switch
        assertTrue(viewModel.uiState.value.selectedQuality.isAuto)
        assertEquals("auto", viewModel.uiState.value.selectedQuality.id)
    }

    @Test
    fun testSingleVariantHls_showsActualResolutionInsteadOfAutoAdaptive() {
        val hlsSingle = ServerSourceOption(
            id = "hls_single",
            serverName = "VidHide › HLS",
            resolutionLabel = "720p",
            streamSource = com.kuneplay.app.core.model.StreamSource(
                url = "https://cdn.example.com/single.m3u8",
                quality = "720p",
                isM3u8 = true,
                container = com.kuneplay.app.core.model.StreamContainer.HLS,
                isAdaptive = false
            )
        )
        viewModel.selectServer(hlsSingle, isUserExplicit = false)

        val singleTrackGroup = TrackGroup(
            Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H264).setWidth(1280).setHeight(720).setAverageBitrate(1_800_000).build()
        )
        val singleTracks = Tracks(
            ImmutableList.of(
                Tracks.Group(singleTrackGroup, false, intArrayOf(androidx.media3.common.C.FORMAT_HANDLED), booleanArrayOf(true))
            )
        )
        viewModel.rebuildUnifiedQualityOptions(singleTracks)

        val qualities = viewModel.uiState.value.availableQualities
        assertEquals(1, qualities.size)
        val singleOpt = qualities.first()
        assertEquals("720p (HD)", singleOpt.label)
        assertEquals(720, singleOpt.height)
        assertEquals("720p", resolveQualityIconAndLabel(singleOpt).second)
        assertEquals("720p HD", resolveQualityFullTitle(singleOpt).second)
    }

    @Test
    fun testMultiVariantHls_showsAutoAdaptiveAndIndividualVariants() {
        val hlsAdaptive = ServerSourceOption(
            id = "hls_multi",
            serverName = "VidLink › Adaptive",
            resolutionLabel = "Auto",
            streamSource = com.kuneplay.app.core.model.StreamSource(
                url = "https://cdn.example.com/master.m3u8",
                quality = "Auto",
                isM3u8 = true,
                container = com.kuneplay.app.core.model.StreamContainer.HLS,
                isAdaptive = true
            )
        )
        viewModel.selectServer(hlsAdaptive, isUserExplicit = false)

        val multiTrackGroup = TrackGroup(
            Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H264).setWidth(1920).setHeight(1080).setAverageBitrate(4_500_000).build(),
            Format.Builder().setSampleMimeType(MimeTypes.VIDEO_H264).setWidth(1280).setHeight(720).setAverageBitrate(2_000_000).build()
        )
        val multiTracks = Tracks(
            ImmutableList.of(
                Tracks.Group(
                    multiTrackGroup,
                    true,
                    intArrayOf(androidx.media3.common.C.FORMAT_HANDLED, androidx.media3.common.C.FORMAT_HANDLED),
                    booleanArrayOf(true, false)
                )
            )
        )
        viewModel.rebuildUnifiedQualityOptions(multiTracks)

        val qualities = viewModel.uiState.value.availableQualities
        assertEquals(3, qualities.size)
        assertEquals("Auto (Adaptive)", qualities[0].label)
        assertEquals("Auto", resolveQualityIconAndLabel(qualities[0]).second)
        assertEquals("1080p (Full HD)", qualities[1].label)
        assertEquals("720p (HD)", qualities[2].label)
    }
}
