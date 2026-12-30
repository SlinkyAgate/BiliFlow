package io.github.roc9579.biliflow.player

import android.app.PendingIntent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

/**
 * M3 媒体会话服务：把全局单例 ExoPlayer 暴露给系统，
 * 由 MediaSessionService 统一管理前台通知与耳机 / 蓝牙媒体按键。
 *
 * 只做播放控制（播放 / 暂停 / 进度），不实现通知栏切视频，
 * 避免系统侧进度与 VerticalPager 的页面状态不同步。
 */
class PlaybackService : MediaSessionService(), KoinComponent {

    private val controller: PlayerController by inject()
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
        val sessionActivity = launchIntent?.let {
            PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
        }
        val builder = MediaSession.Builder(this, controller.player)
        if (sessionActivity != null) builder.setSessionActivity(sessionActivity)
        session = builder.build()
        // 双槽乒乓切页时同步把当前活跃播放器切给 MediaSession，保持系统通知 / 耳机按键一致
        controller.onActivePlayerChanged = { activePlayer ->
            session?.player = activePlayer
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        controller.onActivePlayerChanged = null
        // 只释放会话；ExoPlayer 属于 App 级单例，由应用生命周期统一管理
        session?.release()
        session = null
        super.onDestroy()
    }
}
