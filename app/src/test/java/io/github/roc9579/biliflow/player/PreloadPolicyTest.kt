package io.github.roc9579.biliflow.player

import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.LoadControl
import androidx.media3.exoplayer.analytics.PlayerId
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.SinglePeriodTimeline
import io.github.roc9579.biliflow.data.SettingsStore
import io.github.roc9579.biliflow.data.pickPreferredStreamUrl
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PreloadPolicyTest {
    @Test
    fun prefersOfficialUposNodeOverMcdnOrPcdn() {
        val chosen = pickPreferredStreamUrl(
            baseUrl = "https://xy123x45x67x89xy.mcdn.bilivideo.cn:4483/v1/resource/abc.m4s",
            backupUrls = listOf(
                "https://cn-gdgz-ct-01-01.bilivideo.com/upgcxcode/abc.m4s",
                "https://upos-sz-mirrorcos.bilivideo.com/upgcxcode/abc.m4s"
            )
        )
        assertEquals("https://upos-sz-mirrorcos.bilivideo.com/upgcxcode/abc.m4s", chosen)

        val fallbackOnlyMcdn = pickPreferredStreamUrl(
            baseUrl = "https://xy1.mcdn.bilivideo.cn/a.m4s",
            backupUrls = emptyList()
        )
        assertEquals("https://xy1.mcdn.bilivideo.cn/a.m4s", fallbackOnlyMcdn)
    }

    @Test
    fun longVideosOnlyPreloadOpeningChunk() {
        val (shortVideo, shortAudio) = computePreloadBytes(durationSec = 45, qn = 80)
        val (longVideo, longAudio) = computePreloadBytes(durationSec = 600, qn = 80)
        val (long4kVideo, _) = computePreloadBytes(durationSec = 1800, qn = 120)
        val (lowQnVideo, _) = computePreloadBytes(durationSec = 600, qn = 32)

        assertTrue("Long video should cap opening preload below short video", longVideo < shortVideo)
        assertTrue("Long video audio should stay compact", longAudio <= shortAudio)
        assertTrue("4K opening chunk should exceed 1080P opening chunk", long4kVideo > longVideo)
        assertTrue("Low quality should use smallest preload chunk", lowQnVideo < longVideo)
    }

    @Test
    fun rangeHeaderFormatsExactByteBounds() {
        assertNull(OkHttpStreamDataSource.buildRangeHeader(0L, C.LENGTH_UNSET.toLong()))
        assertEquals("bytes=1024-", OkHttpStreamDataSource.buildRangeHeader(1024L, C.LENGTH_UNSET.toLong()))
        assertEquals("bytes=0-1999999", OkHttpStreamDataSource.buildRangeHeader(0L, 2_000_000L))
        assertEquals("bytes=100-199", OkHttpStreamDataSource.buildRangeHeader(100L, 100L))
    }

    @Test
    fun formatCacheSizeDisplaysMbAndGbCleanly() {
        assertEquals("0 MB", formatCacheSize(0L))
        assertEquals("128.0 MB", formatCacheSize(128L * 1024 * 1024))
        assertEquals("1.00 GB", formatCacheSize(1024L * 1024 * 1024))
        assertEquals("10.00 GB", formatCacheSize(10L * 1024 * 1024 * 1024))
        assertEquals(10_240, SettingsStore.MAX_CACHE_MB)
        assertTrue(SettingsStore.DEFAULT_SMOOTH_MODE)
    }

    @Test
    fun dualSlotSnapshotTracksActiveAndStandbyIndependently() {
        val initial = DualSlotSnapshot(
            activeSlot = 0,
            slot0 = PlayerSlotState(slotIndex = 0, pageIndex = 0, videoKey = "BV1_0", firstFrameRendered = true),
            slot1 = PlayerSlotState(slotIndex = 1, pageIndex = 1, videoKey = "BV2_0", firstFrameRendered = true)
        )
        assertEquals("BV1_0", initial.activeState().videoKey)
        assertEquals("BV2_0", initial.standbyState().videoKey)

        val swapped = initial.copy(activeSlot = 1)
        assertEquals("BV2_0", swapped.activeState().videoKey)
        assertEquals("BV1_0", swapped.standbyState().videoKey)
    }

    @androidx.annotation.OptIn(UnstableApi::class)
    @Test
    fun shortVideoLoadControlDelegatesAllMethodsAndCapsStandbyBuffer() {
        val delegate = DefaultLoadControl.Builder()
            .setBufferDurationsMs(6_000, 15_000, 100, 500)
            .setTargetBufferBytes(20 * 1024 * 1024)
            .setPrioritizeTimeOverSizeThresholds(false)
            .build()
        val loadControl = ShortVideoLoadControl(delegate)
        val playerId = PlayerId.UNSET
        val timeline = SinglePeriodTimeline(
            60_000_000L,
            /* isSeekable = */ true,
            /* isDynamic = */ false,
            /* useLiveConfiguration = */ false,
            /* manifest = */ null,
            MediaItem.EMPTY
        )
        val periodId = MediaSource.MediaPeriodId(timeline.getUidOfPeriod(0))

        loadControl.onPrepared(playerId)
        assertNotNull(loadControl.getAllocator(playerId))
        assertEquals(0L, loadControl.getBackBufferDurationUs(playerId))
        assertFalse(loadControl.retainBackBufferFromKeyframe(playerId))

        val standbyUnderCap = LoadControl.Parameters(
            playerId,
            timeline,
            periodId,
            0L,
            1_000_000L,
            1f,
            false,
            false,
            C.TIME_UNSET,
            0L
        )
        val standbyOverCap = LoadControl.Parameters(
            playerId,
            timeline,
            periodId,
            0L,
            3_500_000L,
            1f,
            false,
            false,
            C.TIME_UNSET,
            0L
        )
        val activeMidBuffer = LoadControl.Parameters(
            playerId,
            timeline,
            periodId,
            0L,
            4_000_000L,
            1f,
            true,
            false,
            C.TIME_UNSET,
            0L
        )

        assertTrue(loadControl.shouldContinueLoading(standbyUnderCap))
        assertFalse(loadControl.shouldContinueLoading(standbyOverCap))
        assertTrue(loadControl.shouldContinueLoading(activeMidBuffer))
        assertTrue(loadControl.shouldStartPlayback(activeMidBuffer))
        assertEquals(
            delegate.shouldContinuePreloading(playerId, timeline, periodId, 1_000_000L),
            loadControl.shouldContinuePreloading(playerId, timeline, periodId, 1_000_000L)
        )
        loadControl.onStopped(playerId)
        loadControl.onReleased(playerId)
    }
}
