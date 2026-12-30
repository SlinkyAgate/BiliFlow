package io.github.roc9579.biliflow.data

import io.github.roc9579.biliflow.data.model.CustomFeedSpec
import io.github.roc9579.biliflow.data.model.FavoriteFolder
import io.github.roc9579.biliflow.data.model.QuickFavoriteDecision
import io.github.roc9579.biliflow.data.model.computeFavoriteFolderDiff
import io.github.roc9579.biliflow.data.model.mergeFavoriteFolders
import io.github.roc9579.biliflow.data.model.resolveDefaultFavoriteFolder
import io.github.roc9579.biliflow.data.model.resolveQuickFavoriteDecision
import io.github.roc9579.biliflow.data.model.resolveSelectedFavoriteFolder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FavoriteFolderTest {
    @Test
    fun mergePreservesCreatedFirstAndDeduplicatesByIdAndSeason() {
        val created = listOf(
            FavoriteFolder(id = 100L, title = "默认收藏夹", mediaCount = 12, isCreated = true),
            FavoriteFolder(id = 200L, title = "学习", mediaCount = 5, isCreated = true)
        )
        val collected = listOf(
            // 同 id 但同为收藏夹（非合集）应去重
            FavoriteFolder(id = 200L, title = "学习重复", mediaCount = 5, isCreated = false, isSeason = false),
            // 同 id 但为合集（isSeason = true）属于不同命名空间，应保留
            FavoriteFolder(id = 200L, title = "精选合集", mediaCount = 8, isCreated = false, isSeason = true),
            FavoriteFolder(id = 300L, title = "他人收藏夹", mediaCount = 20, isCreated = false, isSeason = false)
        )

        val merged = mergeFavoriteFolders(created, collected)

        assertEquals(4, merged.size)
        assertEquals(listOf("默认收藏夹", "学习", "精选合集", "他人收藏夹"), merged.map { it.title })
        assertTrue(merged[2].isSeason)
    }

    @Test
    fun resolvePrefersRequestedFolderAndFallsBackToFirst() {
        val folders = listOf(
            FavoriteFolder(id = 100L, title = "默认收藏夹", isCreated = true),
            FavoriteFolder(id = 200L, title = "音乐", isCreated = true),
            FavoriteFolder(id = 200L, title = "公开合集", isCreated = false, isSeason = true)
        )

        assertEquals("默认收藏夹", resolveSelectedFavoriteFolder(folders, 0L, false)?.title)
        assertEquals("音乐", resolveSelectedFavoriteFolder(folders, 200L, false)?.title)
        assertEquals("公开合集", resolveSelectedFavoriteFolder(folders, 200L, true)?.title)
        assertEquals("默认收藏夹", resolveSelectedFavoriteFolder(folders, 999L, false)?.title)
        assertNull(resolveSelectedFavoriteFolder(emptyList(), 200L, false))
    }

    @Test
    fun customFeedSpecLibraryClassificationCoversSpecificFolders() {
        val folderSpec = FavoriteFolder(id = 200L, title = "音乐", isSeason = false).toSpec()
        val seasonSpec = FavoriteFolder(id = 300L, title = "合集", isSeason = true).toSpec()

        assertTrue(CustomFeedSpec.History.isLibrary)
        assertTrue(CustomFeedSpec.WatchLater.isLibrary)
        assertTrue(CustomFeedSpec.Favorites().isLibrary)
        assertTrue(folderSpec.isLibrary)
        assertTrue(seasonSpec.isLibrary)
        assertEquals("音乐", folderSpec.label)
        assertEquals(200L, folderSpec.mediaId)
        assertFalse(folderSpec.isSeason)
        assertTrue(seasonSpec.isSeason)

        assertFalse(CustomFeedSpec.Search("kotlin").isLibrary)
        assertFalse(CustomFeedSpec.Author(1L, "UP").isLibrary)
        assertFalse(CustomFeedSpec.Related("BV1xx").isLibrary)
    }

    @Test
    fun resolveDefaultFolderPrefersDefaultFlagThenFirst() {
        val folders = listOf(
            FavoriteFolder(id = 200L, title = "自定义", isDefault = false),
            FavoriteFolder(id = 100L, title = "默认收藏夹", isDefault = true)
        )
        assertEquals(100L, resolveDefaultFavoriteFolder(folders)?.id)

        val fallbackFolders = listOf(
            FavoriteFolder(id = 300L, title = "首个收藏夹", isDefault = false),
            FavoriteFolder(id = 400L, title = "第二个", isDefault = false)
        )
        assertEquals(300L, resolveDefaultFavoriteFolder(fallbackFolders)?.id)
        assertNull(resolveDefaultFavoriteFolder(emptyList()))
    }

    @Test
    fun computeDiffHandlesMultiSelectAddRemoveAndNoOp() {
        val ordered = listOf(100L, 200L, 300L, 400L)

        val multiAdd = computeFavoriteFolderDiff(
            initialIds = emptySet(),
            selectedIds = setOf(300L, 100L),
            orderedFolderIds = ordered
        )
        assertTrue(multiAdd.hasChanges)
        assertEquals(listOf(100L, 300L), multiAdd.addIds)
        assertEquals(emptyList<Long>(), multiAdd.removeIds)

        val mixed = computeFavoriteFolderDiff(
            initialIds = setOf(100L, 200L),
            selectedIds = setOf(200L, 300L, 400L),
            orderedFolderIds = ordered
        )
        assertTrue(mixed.hasChanges)
        assertEquals(listOf(300L, 400L), mixed.addIds)
        assertEquals(listOf(100L), mixed.removeIds)

        val unchanged = computeFavoriteFolderDiff(
            initialIds = setOf(100L, 300L),
            selectedIds = setOf(300L, 100L),
            orderedFolderIds = ordered
        )
        assertFalse(unchanged.hasChanges)
        assertEquals(emptyList<Long>(), unchanged.addIds)
        assertEquals(emptyList<Long>(), unchanged.removeIds)
    }

    @Test
    fun quickFavoriteDecisionCoversDefaultToggleAndCustomFolderPicker() {
        val defaultFolder = FavoriteFolder(id = 100L, title = "默认收藏夹", isDefault = true)
        val musicFolder = FavoriteFolder(id = 200L, title = "音乐")
        val studyFolder = FavoriteFolder(id = 300L, title = "学习")

        assertEquals(QuickFavoriteDecision.NoFolders, resolveQuickFavoriteDecision(emptyList()))

        val addDecision = resolveQuickFavoriteDecision(listOf(defaultFolder, musicFolder))
        assertEquals(QuickFavoriteDecision.AddToDefault(defaultFolder), addDecision)

        val removeDecision = resolveQuickFavoriteDecision(
            listOf(defaultFolder.copy(containsVideo = true), musicFolder)
        )
        assertEquals(
            QuickFavoriteDecision.RemoveFromDefault(defaultFolder.copy(containsVideo = true)),
            removeDecision
        )

        val customOnly = listOf(defaultFolder, musicFolder.copy(containsVideo = true))
        assertEquals(QuickFavoriteDecision.OpenPicker(customOnly), resolveQuickFavoriteDecision(customOnly))

        val multiFolders = listOf(
            defaultFolder.copy(containsVideo = true),
            musicFolder.copy(containsVideo = true),
            studyFolder
        )
        assertEquals(QuickFavoriteDecision.OpenPicker(multiFolders), resolveQuickFavoriteDecision(multiFolders))
    }
}
