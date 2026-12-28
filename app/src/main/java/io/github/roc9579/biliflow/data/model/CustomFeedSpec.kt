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

    /** 发现页的排行榜 / 分区 / 每周必看结果。 */
    data class Discover(val kind: String, val rid: Int = 0, val labelText: String) : CustomFeedSpec(labelText)

    data object LocalHistory : CustomFeedSpec("本地观看记录")
    data object History : CustomFeedSpec("历史记录")
    data object WatchLater : CustomFeedSpec("稍后再看")
    data object Favorites : CustomFeedSpec("收藏夹")
}
