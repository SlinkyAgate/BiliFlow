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

    /** 实心爱心：已点赞状态。 */
    val HeartFilled: ImageVector by lazy {
        heartIcon("HeartFilled", filled = true)
    }

    /** 空心爱心：未点赞状态，描边粗细与菜单 / 放大镜 / 评论图标一致。 */
    val HeartOutline: ImageVector by lazy {
        heartIcon("HeartOutline", filled = false)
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
