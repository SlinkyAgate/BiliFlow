package io.github.roc9579.biliflow.ui.feed

import io.github.roc9579.biliflow.data.extractArchiveCid
import io.github.roc9579.biliflow.data.model.PagePart
import org.junit.Assert.assertEquals
import org.junit.Test

class AutoAdvancePolicyTest {

    @Test
    fun advancesToNextVideoInFavoritesList() {
        val action = resolveAutoAdvanceAction(
            endedPage = 3,
            itemCount = 20,
            parts = listOf(PagePart(cid = 1001L, page = 1, part = "P1")),
            currentPartCid = 0L,
            hasMorePages = true
        )
        assertEquals(AutoAdvanceAction.ScrollToPage(4), action)
    }

    @Test
    fun advancesToNextPartBeforeScrollingToNextVideo() {
        val p1 = PagePart(cid = 1001L, page = 1, part = "上集")
        val p2 = PagePart(cid = 1002L, page = 2, part = "下集")

        val fromFirstPart = resolveAutoAdvanceAction(
            endedPage = 0,
            itemCount = 10,
            parts = listOf(p1, p2),
            currentPartCid = 0L,
            hasMorePages = true
        )
        assertEquals(AutoAdvanceAction.NextPart(p2), fromFirstPart)

        val fromLastPart = resolveAutoAdvanceAction(
            endedPage = 0,
            itemCount = 10,
            parts = listOf(p1, p2),
            currentPartCid = p2.cid,
            hasMorePages = true
        )
        assertEquals(AutoAdvanceAction.ScrollToPage(1), fromLastPart)
    }

    @Test
    fun requestsNextPageAtFavoritesPageBoundaryAndStopsWhenExhausted() {
        val needMore = resolveAutoAdvanceAction(
            endedPage = 19,
            itemCount = 20,
            parts = emptyList(),
            currentPartCid = 0L,
            hasMorePages = true
        )
        assertEquals(AutoAdvanceAction.NeedLoadMore, needMore)

        val endOfFolder = resolveAutoAdvanceAction(
            endedPage = 19,
            itemCount = 20,
            parts = emptyList(),
            currentPartCid = 0L,
            hasMorePages = false
        )
        assertEquals(AutoAdvanceAction.None, endOfFolder)
    }

    @Test
    fun extractsFavoritesUgcFirstCidWhenTopLevelCidMissing() {
        assertEquals(123456L, extractArchiveCid(topLevelCid = 123456L, ugcFirstCid = 999L))
        assertEquals(789012L, extractArchiveCid(topLevelCid = 0L, ugcFirstCid = 789012L))
        assertEquals(0L, extractArchiveCid(topLevelCid = 0L, ugcFirstCid = 0L))
    }
}
