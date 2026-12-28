package io.github.roc9579.biliflow.data.model

/**
 * 一页评论 + 接口给出的评论总数。
 *
 * 推荐流 item 的 stat 不含 reply，用评论接口的 data.page.count 回填计数，
 * 避免额外逐条请求稿件统计接口。
 */
data class CommentPage(
    val comments: List<CommentItem>,
    val totalCount: Int? = null,
    val hasMore: Boolean = false
)
