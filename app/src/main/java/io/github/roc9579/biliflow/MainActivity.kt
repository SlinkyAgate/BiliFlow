package io.github.roc9579.biliflow

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.util.Rational
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.core.view.WindowCompat
import io.github.roc9579.biliflow.player.PlaybackService
import io.github.roc9579.biliflow.ui.feed.FeedScreen
import io.github.roc9579.biliflow.ui.theme.BiliFlowTheme

class MainActivity : ComponentActivity() {

    private val pipMode = mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // 系统媒体会话 / 前台通知：服务与 App 共享同一个全局播放器
        startService(Intent(this, PlaybackService::class.java))
        setContent {
            BiliFlowTheme {
                FeedScreen(pipMode = pipMode.value)
            }
        }
    }

    /** 用户按 Home / 上滑离开时进入画中画，继续由前台服务承载播放。 */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!isInPictureInPictureMode) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        pipMode.value = isInPictureInPictureMode
    }
}
