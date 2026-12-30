package io.github.roc9579.biliflow.data.model

/**
 * 刷流的临时来源：搜索结果 / UP 主投稿 / 账号个人内容。
 *
 * 与正式三源（推荐 / 关注 / 热门）一样，只按平台返回顺序消费，不排序、不加权、不自建推荐。
 */
sealed class CustomFeedSpec(open val label: String) {
    data class Search(
        val keyword: String,
        val order: String = "totalrank",
        val duration: Int = 0,
        val partition: String = "",
        val tab: String = "video"
    ) : CustomFeedSpec("搜索：$keyword")

    data class Author(val mid: Long, val name: String) : CustomFeedSpec(name)

    /** 某条视频的官方相关推荐，按返回顺序直接进刷流。 */
    data class Related(val bvid: String, val title: String = "相关推荐") : CustomFeedSpec("相关推荐：$title")

    data object History : CustomFeedSpec("历史记录")
    data object WatchLater : CustomFeedSpec("稍后再看")

    /**
     * 收藏夹（支持全部创建的收藏夹与收藏/订阅的收藏夹、合集）：
     * mediaId == 0L 表示入口默认态，由收藏夹页加载全部收藏夹并默认选中首个；
     * 选定具体收藏夹后携带 mediaId 与 isSeason，刷流翻页与返回卡片页时均锁定该收藏夹。
     */
    data class Favorites(
        val mediaId: Long = 0L,
        val folderTitle: String = "收藏夹",
        val isSeason: Boolean = false
    ) : CustomFeedSpec(folderTitle)

    /** 是否属于侧边栏「个人内容」实时卡片页（不写入本地刷流缓存）。 */
    val isLibrary: Boolean
        get() = this is History || this is WatchLater || this is Favorites
}
