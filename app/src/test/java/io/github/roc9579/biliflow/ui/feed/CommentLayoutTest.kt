package io.github.roc9579.biliflow.ui.feed

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 评论区贴合视频底边的排版计算单测（1080×2400 基准屏）。 */
class CommentLayoutTest {

    private fun layoutFor(aspect: Float): CommentLayout =
        computeCommentLayout(screenWidth = 1080f, screenHeight = 2400f, videoAspect = aspect)

    /** 视频中心 + 位移 → 视频底边相对屏幕顶部的像素位置。 */
    private fun videoBottom(layout: CommentLayout, aspect: Float): Float {
        val fitWidth = minOf(1080f, 2400f * aspect)
        val fitHeight = fitWidth / aspect
        val centerY = 2400f * 0.5f + layout.videoLiftFraction * 2400f
        return centerY + fitHeight * 0.5f
    }

    @Test
    fun landscape16x9_sheetTopMatchesVideoBottom() {
        val layout = layoutFor(16f / 9f)
        val sheetTop = 2400f * (1f - layout.sheetHeightFraction)
        assertEquals(sheetTop, videoBottom(layout, 16f / 9f), 0.5f)
        assertTrue("横屏评论区应占约七成屏幕", layout.sheetHeightFraction in 0.69f..0.70f)
    }

    @Test
    fun ultraWide21x9_cappedSheetStillTouchesVideoBottom() {
        val layout = layoutFor(21f / 9f)
        assertEquals(CommentSheetMaxHeightFraction, layout.sheetHeightFraction, 0.0001f)
        val sheetTop = 2400f * (1f - layout.sheetHeightFraction)
        assertEquals(sheetTop, videoBottom(layout, 21f / 9f), 0.5f)
    }

    @Test
    fun tall9x16_sheetCoversLowerPartOfVideoWithoutShrinking() {
        val layout = layoutFor(9f / 16f)
        assertEquals(CommentSheetMinHeightFraction, layout.sheetHeightFraction, 0.0001f)
        val sheetTop = 2400f * (1f - layout.sheetHeightFraction)
        val bottom = videoBottom(layout, 9f / 16f)
        // 高视频保持原尺寸上移，底边超过面板顶边 → 面板覆盖画面下方一部分
        assertTrue("评论区应覆盖视频下方一部分", bottom > sheetTop + 60f)
        // 视频顶边停在安全区 topInset = 5% 屏高
        val centerY = 2400f * 0.5f + layout.videoLiftFraction * 2400f
        val fitHeight = 1080f / (9f / 16f)
        assertEquals(120f, centerY - fitHeight * 0.5f, 0.5f)
    }

    @Test
    fun squareVideo_keepsMinimumSheetAndSlightOverlap() {
        val layout = layoutFor(1f)
        assertEquals(CommentSheetMinHeightFraction, layout.sheetHeightFraction, 0.0001f)
        val sheetTop = 2400f * (1f - layout.sheetHeightFraction)
        val bottom = videoBottom(layout, 1f)
        assertTrue(bottom >= sheetTop - 0.5f)
        assertTrue(bottom - sheetTop < 80f)
    }
}
