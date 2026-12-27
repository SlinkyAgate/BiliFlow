package io.github.roc9579.biliflow.data

/** 首版刷流的三个内容来源；后续由数据源层映射到对应的官方分发接口。 */
enum class FeedSource(val label: String) {
    RECOMMEND("推荐"),
    FOLLOWING("关注"),
    TRENDING("热门")
}
