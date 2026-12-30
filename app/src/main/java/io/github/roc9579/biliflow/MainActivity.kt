package io.github.roc9579.biliflow

import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import io.github.roc9579.biliflow.data.SettingsStore
import io.github.roc9579.biliflow.player.PlaybackService
import io.github.roc9579.biliflow.player.PlaybackState
import io.github.roc9579.biliflow.player.PlayerController
import io.github.roc9579.biliflow.ui.feed.FeedScreen
import io.github.roc9579.biliflow.ui.theme.BiliFlowTheme
import kotlinx.coroutines.launch
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class MainActivity : ComponentActivity(), KoinComponent {

    private val pipMode = mutableStateOf(false)
    private val settings by lazy { SettingsStore(applicationContext) }
    private val controller: PlayerController by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        WindowCompat.setDecorFitsSystemWindows(window, false)
        // 视频播放 / 加载 / 缓冲期间保持屏幕常亮，避免看视频时自动息屏；
        // 暂停、定时关闭、播放结束或切到后台后立即释放常亮标志，正常省电息屏。
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                controller.state.collect { state ->
                    val keepAwake = state is PlaybackState.Playing ||
                        state is PlaybackState.Buffering ||
                        state is PlaybackState.Loading ||
                        state is PlaybackState.Ready
                    if (keepAwake) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    }
                }
            }
        }
        // 系统媒体会话 / 前台通知：服务与 App 共享同一个全局播放器
        startService(Intent(this, PlaybackService::class.java))
        setContent {
            BiliFlowTheme {
                FeedScreen(pipMode = pipMode.value)
            }
        }
    }

    /** 离开前台立即暂停：后台播放默认关闭，只有用户在设置中主动开启或处于小窗时才允许继续。 */
    override fun onStop() {
        super.onStop()
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (!settings.backgroundPlayEnabled && !isInPictureInPictureMode) {
            controller.pauseAll()
        }
    }

    /** 用户按 Home / 上滑离开时进入画中画：默认关闭，仅设置中主动开启后生效。 */
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (!settings.pipEnabled) return
        if (isInPictureInPictureMode || isFinishing || isDestroyed) return
        val supportsPip = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        if (!supportsPip) return
        try {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        } catch (_: Exception) {
            // 系统不支持或当前状态不允许小窗时静默留在后台，不影响播放服务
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
