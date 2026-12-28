package io.github.roc9579.biliflow.data.model

/** 热搜榜条目。 */
data class HotSearchItem(
    val keyword: String,
    val showName: String,
    val hot: Int = 0
)

/** 搜索结果中的 UP 主条目。 */
data class SearchAuthor(
    val mid: Long,
    val name: String,
    val face: String,
    val fans: Long = 0,
    val sign: String = "",
    val videoCount: Int = 0
)

/** 分类搜索结果；videos / authors 按官方返回顺序原样保留。 */
data class SearchResult(
    val videos: List<VideoItem> = emptyList(),
    val authors: List<SearchAuthor> = emptyList(),
    val totalCount: Int? = null
)

/** UP 主资料卡（不含任何账号凭据）。 */
data class AuthorProfile(
    val mid: Long,
    val name: String,
    val face: String,
    val fans: Long = 0,
    val sign: String = "",
    val videoCount: Int = 0,
    val following: Boolean = false
)
