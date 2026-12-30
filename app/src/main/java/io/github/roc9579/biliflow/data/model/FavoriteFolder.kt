package io.github.roc9579.biliflow.data.model

/** 官方收藏夹 / 订阅合集条目（按官方返回顺序展示）。 */
data class FavoriteFolder(
    val id: Long,
    val title: String,
    val mediaCount: Int = 0,
    val isCreated: Boolean = true,
    val isSeason: Boolean = false,
    val isPrivate: Boolean = false,
    val author: String = "",
    /** 是否为账号自带的默认收藏夹（官方 attr 第 1 位为 0，缺失标记时回退首个自建收藏夹）。 */
    val isDefault: Boolean = false,
    /** 按指定视频查询收藏夹列表时，该视频当前是否已存在于此收藏夹（对应 fav_state == 1）。 */
    val containsVideo: Boolean = false
) {
    fun toSpec(): CustomFeedSpec.Favorites = CustomFeedSpec.Favorites(
        mediaId = id,
        folderTitle = title,
        isSeason = isSeason
    )
}

/**
 * 合并「我创建的收藏夹」与「收藏与订阅的收藏夹 / 合集」：
 * 保持官方顺序（创建在前、订阅在后），按 (id, isSeason) 去重。
 */
internal fun mergeFavoriteFolders(
    created: List<FavoriteFolder>,
    collected: List<FavoriteFolder>
): List<FavoriteFolder> {
    if (collected.isEmpty()) return created.distinctBy { it.id to it.isSeason }
    val seen = HashSet<Pair<Long, Boolean>>(created.size + collected.size)
    return buildList(created.size + collected.size) {
        created.forEach { if (seen.add(it.id to it.isSeason)) add(it) }
        collected.forEach { if (seen.add(it.id to it.isSeason)) add(it) }
    }
}

/**
 * 从官方收藏夹列表中解析当前应选中的收藏夹：
 * 优先匹配上一次选中或入口指定的 (mediaId, isSeason)，不存在时回退首个收藏夹（通常为默认收藏夹）。
 */
internal fun resolveSelectedFavoriteFolder(
    folders: List<FavoriteFolder>,
    preferredId: Long,
    preferredIsSeason: Boolean
): FavoriteFolder? {
    if (folders.isEmpty()) return null
    if (preferredId > 0L) {
        folders.firstOrNull { it.id == preferredId && it.isSeason == preferredIsSeason }?.let { return it }
    }
    return folders.first()
}

/** 解析账号默认收藏夹：优先匹配 [FavoriteFolder.isDefault]，否则回退列表首位。 */
internal fun resolveDefaultFavoriteFolder(folders: List<FavoriteFolder>): FavoriteFolder? =
    folders.firstOrNull { it.isDefault } ?: folders.firstOrNull()

/** 多选收藏夹提交差异：只向官方接口提交新增与移出的集合。 */
internal data class FavoriteFolderDiff(
    val addIds: List<Long>,
    val removeIds: List<Long>
) {
    val hasChanges: Boolean get() = addIds.isNotEmpty() || removeIds.isNotEmpty()
}

internal fun computeFavoriteFolderDiff(
    initialIds: Set<Long>,
    selectedIds: Set<Long>,
    orderedFolderIds: List<Long>
): FavoriteFolderDiff {
    val orderedSet = orderedFolderIds.toSet()
    val addIds = buildList {
        orderedFolderIds.forEach { id -> if (id in selectedIds && id !in initialIds) add(id) }
        selectedIds.forEach { id -> if (id !in orderedSet && id !in initialIds) add(id) }
    }
    val removeIds = buildList {
        orderedFolderIds.forEach { id -> if (id in initialIds && id !in selectedIds) add(id) }
        initialIds.forEach { id -> if (id !in orderedSet && id !in selectedIds) add(id) }
    }
    return FavoriteFolderDiff(addIds = addIds, removeIds = removeIds)
}

/** 首页单击收藏按钮的决策结果（纯 Kotlin，便于单测验证）。 */
internal sealed interface QuickFavoriteDecision {
    data class AddToDefault(val folder: FavoriteFolder) : QuickFavoriteDecision
    data class RemoveFromDefault(val folder: FavoriteFolder) : QuickFavoriteDecision
    data class OpenPicker(val folders: List<FavoriteFolder>) : QuickFavoriteDecision
    data object NoFolders : QuickFavoriteDecision
}

/**
 * 首页单击收藏按钮策略：
 * - 未收藏于任何文件夹：一键加入默认收藏夹；
 * - 仅收藏于默认收藏夹：一键从默认收藏夹取消收藏；
 * - 已收藏于自定义或多个收藏夹：直接展开多选收藏夹面板，避免误删或 11202 错误。
 */
internal fun resolveQuickFavoriteDecision(folders: List<FavoriteFolder>): QuickFavoriteDecision {
    val defaultFolder = resolveDefaultFavoriteFolder(folders) ?: return QuickFavoriteDecision.NoFolders
    val contained = folders.filter { it.containsVideo }
    return when {
        contained.isEmpty() -> QuickFavoriteDecision.AddToDefault(defaultFolder)
        contained.size == 1 && contained.first().id == defaultFolder.id ->
            QuickFavoriteDecision.RemoveFromDefault(defaultFolder)
        else -> QuickFavoriteDecision.OpenPicker(folders)
    }
}
