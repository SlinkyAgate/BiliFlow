package io.github.roc9579.biliflow.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * BiliFlow 自绘线性图标族：统一 24×24 视口、2px 等比描边、圆头圆角连接。
 *
 * 顶栏三横线菜单 / 搜索放大镜与右侧栏爱心 / 评论图标共用同一套描边与光学尺寸，
 * 替换 Material 默认图标（其填充式三横线、粗描边与缺口风格和液态玻璃控件不统一）。
 * 所有图标只画几何路径，颜色交由 Compose `Icon(tint = ...)` 统一着色。
 */
object AppIcons {

    /** 三横线菜单：三条等长圆头横线，上下间距均衡，视觉重心居中。 */
    val Menu: ImageVector by lazy {
        strokeIcon("Menu") {
            moveTo(4f, 6.5f); lineTo(20f, 6.5f)
            moveTo(4f, 12f); lineTo(20f, 12f)
            moveTo(4f, 17.5f); lineTo(20f, 17.5f)
        }
    }

    /** 搜索放大镜：正圆镜片 + 45° 圆头手柄，手柄端点落在圆角安全区内。 */
    val Search: ImageVector by lazy {
        strokeIcon("Search") {
            moveTo(4.5f, 10.8f)
            arcTo(6.3f, 6.3f, 0f, false, true, 17.1f, 10.8f)
            arcTo(6.3f, 6.3f, 0f, false, true, 4.5f, 10.8f)
            close()
            moveTo(15.25f, 15.25f)
            lineTo(19.6f, 19.6f)
        }
    }

    /** 评论气泡：圆角气泡 + 左下小尾巴 + 三颗圆点，与抖音评论图标语义一致。 */
    val Comment: ImageVector by lazy {
        ImageVector.Builder(
            name = "Comment",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(8f, 5f)
                lineTo(16f, 5f)
                quadTo(20f, 5f, 20f, 9f)
                lineTo(20f, 13f)
                quadTo(20f, 17f, 16f, 17f)
                lineTo(11.6f, 17f)
                lineTo(8.1f, 20.2f)
                quadTo(7.6f, 20.6f, 7.7f, 19.95f)
                lineTo(8.3f, 17f)
                quadTo(4f, 17f, 4f, 13f)
                lineTo(4f, 9f)
                quadTo(4f, 5f, 8f, 5f)
                close()
            }
            // 三颗圆点：用短圆弧闭合绘制，随 tint 一起着色
            path(
                fill = SolidColor(Color.White),
                strokeLineWidth = 0f
            ) {
                dot(8.2f, 11f, 1.05f)
                dot(12f, 11f, 1.05f)
                dot(15.8f, 11f, 1.05f)
            }
        }.build()
    }

    /** 实心爱心：评论区点赞状态。 */
    val HeartFilled: ImageVector by lazy {
        heartIcon("HeartFilled", filled = true)
    }

    /** 空心爱心：评论区未点赞状态，描边粗细与菜单 / 放大镜 / 评论图标一致。 */
    val HeartOutline: ImageVector by lazy {
        heartIcon("HeartOutline", filled = false)
    }

    /** B 站官方点赞：朝上的大拇指（实心，已点赞）。 */
    val ThumbUpFilled: ImageVector by lazy {
        thumbIcon("ThumbUpFilled", filled = true, down = false)
    }

    /** B 站官方点赞：朝上的大拇指（线性，未点赞）。 */
    val ThumbUpOutline: ImageVector by lazy {
        thumbIcon("ThumbUpOutline", filled = false, down = false)
    }

    /** B 站官方「不喜欢」：朝下的大拇指（线性）。 */
    val ThumbDownOutline: ImageVector by lazy {
        thumbIcon("ThumbDownOutline", filled = false, down = true)
    }

    /** B 站官方投币：圆形硬币内嵌「币」字。 */
    val Coin: ImageVector by lazy {
        ImageVector.Builder(
            name = "Coin",
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(2.7f, 12f)
                arcTo(9.3f, 9.3f, 0f, true, true, 21.3f, 12f)
                arcTo(9.3f, 9.3f, 0f, true, true, 2.7f, 12f)
                close()
            }
            // 简化「币」字：顶横 + 「巾」部 + 中竖
            path(
                stroke = SolidColor(Color.White),
                strokeLineWidth = 1.7f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(8.1f, 8.1f); lineTo(15.9f, 8.1f)
                moveTo(12f, 6.3f); lineTo(12f, 17.7f)
                moveTo(9.4f, 10.6f)
                lineTo(14.6f, 10.6f)
                lineTo(14.6f, 14.6f)
                quadTo(14.6f, 16.2f, 13f, 16.2f)
                lineTo(11f, 16.2f)
                quadTo(9.4f, 16.2f, 9.4f, 14.6f)
                close()
            }
        }.build()
    }

    /** B 站官方收藏：五角星（实心，已收藏）。 */
    val StarFilled: ImageVector by lazy {
        starIcon("StarFilled", filled = true)
    }

    /** B 站官方收藏：五角星（线性，未收藏）。 */
    val StarOutline: ImageVector by lazy {
        starIcon("StarOutline", filled = false)
    }

    private fun heartIcon(name: String, filled: Boolean): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = if (filled) SolidColor(Color.White) else null,
                stroke = if (filled) null else SolidColor(Color.White),
                strokeLineWidth = if (filled) 0f else 1.9f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 20.4f)
                curveTo(11.5f, 20.4f, 3.2f, 15.2f, 3.2f, 9.3f)
                curveTo(3.2f, 6.4f, 5.5f, 4.2f, 8.3f, 4.2f)
                curveTo(10f, 4.2f, 11.4f, 5.1f, 12f, 6.35f)
                curveTo(12.6f, 5.1f, 14f, 4.2f, 15.7f, 4.2f)
                curveTo(18.5f, 4.2f, 20.8f, 6.4f, 20.8f, 9.3f)
                curveTo(20.8f, 15.2f, 12.5f, 20.4f, 12f, 20.4f)
                close()
            }
        }.build()

    /**
     * B 站点赞 / 不喜欢大拇指：左侧独立腕部 + 右侧拇指与四指连体掌部。
     * [down] 时把全部纵坐标按 24 中轴镜像，得到与点赞严格对称的「不喜欢」图标。
     */
    private fun thumbIcon(name: String, filled: Boolean, down: Boolean): ImageVector {
        fun fy(y: Float): Float = if (down) 24f - y else y
        return ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            val pathBuilder: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit = {
                // 腕部
                moveTo(2.5f, fy(10.6f))
                lineTo(6.1f, fy(10.6f))
                lineTo(6.1f, fy(19.8f))
                lineTo(3.4f, fy(19.8f))
                quadTo(2.5f, fy(19.8f), 2.5f, fy(18.9f))
                close()
                // 拇指与四指掌部
                moveTo(7.2f, fy(10.6f))
                lineTo(11.4f, fy(3.6f))
                quadTo(12.5f, fy(1.9f), 14.4f, fy(2.3f))
                quadTo(15.9f, fy(2.6f), 15.9f, fy(4.4f))
                lineTo(15.5f, fy(6.9f))
                lineTo(19.1f, fy(6.9f))
                quadTo(21.4f, fy(6.9f), 21.9f, fy(9.1f))
                lineTo(23f, fy(15.3f))
                quadTo(23.4f, fy(17.6f), 21.8f, fy(19f))
                quadTo(21f, fy(19.8f), 19.8f, fy(19.8f))
                lineTo(7.2f, fy(19.8f))
                close()
            }
            path(
                fill = if (filled) SolidColor(Color.White) else null,
                stroke = if (filled) null else SolidColor(Color.White),
                strokeLineWidth = if (filled) 0f else 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
                pathBuilder = pathBuilder
            )
        }.build()
    }

    /** B 站收藏五角星：圆角连接，线宽与点赞 / 投币保持一致。 */
    private fun starIcon(name: String, filled: Boolean): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 24.dp,
            defaultHeight = 24.dp,
            viewportWidth = 24f,
            viewportHeight = 24f
        ).apply {
            path(
                fill = if (filled) SolidColor(Color.White) else null,
                stroke = if (filled) null else SolidColor(Color.White),
                strokeLineWidth = if (filled) 0f else 1.85f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            ) {
                moveTo(12f, 3.1f)
                lineTo(14.75f, 8.7f)
                lineTo(20.9f, 9.56f)
                lineTo(16.45f, 13.84f)
                lineTo(17.54f, 19.94f)
                lineTo(12f, 17.02f)
                lineTo(6.46f, 19.94f)
                lineTo(7.55f, 13.84f)
                lineTo(3.1f, 9.56f)
                lineTo(9.25f, 8.7f)
                close()
            }
        }.build()

    private fun strokeIcon(
        name: String,
        block: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 2f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = block
        )
    }.build()

    /** 在 PathBuilder 中以两段半圆画实心圆点。 */
    private fun androidx.compose.ui.graphics.vector.PathBuilder.dot(cx: Float, cy: Float, r: Float) {
        moveTo(cx - r, cy)
        arcTo(r, r, 0f, true, true, cx + r, cy)
        arcTo(r, r, 0f, true, true, cx - r, cy)
        close()
    }
}
