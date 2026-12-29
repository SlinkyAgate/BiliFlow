package io.github.roc9579.biliflow.player

import android.view.LayoutInflater
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import io.github.roc9579.biliflow.R

/** 单个共享 ExoPlayer 的全屏渲染容器；TextureView 以便参与玻璃折射图层合成。 */
@Composable
fun VideoPlayer(
    player: ExoPlayer,
    modifier: Modifier = Modifier,
    /** 暴露承载画面的 TextureView，供切换转场瞬间抓取当前帧作为过渡底图；释放时回调 null。 */
    onTextureView: ((TextureView?) -> Unit)? = null
) {
    AndroidView(
        modifier = modifier,
        factory = { context ->
            (LayoutInflater.from(context).inflate(R.layout.player_texture_view, null) as PlayerView).apply {
                // 关闭首帧渲染前的黑色快门，让下层的封面 / 占位画面透出，避免加载阶段黑屏
                setShutterBackgroundColor(android.graphics.Color.TRANSPARENT)
                onTextureView?.invoke(videoSurfaceView as? TextureView)
            }
        },
        update = { view ->
            if (view.player != player) {
                view.player = player
            }
        },
        onRelease = { view ->
            view.player = null
            onTextureView?.invoke(null)
        }
    )
}
