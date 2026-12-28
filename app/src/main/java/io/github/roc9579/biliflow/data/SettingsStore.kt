package io.github.roc9579.biliflow.data

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf

/**
 * 本地偏好设置：只保存展示与播放偏好、搜索历史，不含任何账号凭据，不上传。
 */
class SettingsStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("biliflow_settings", Context.MODE_PRIVATE)

    /** 偏好变更版本号：Compose 界面读取它即可在设置变更后自动重组，不必把 SharedPreferences 变成 Flow。 */
    private val _revision = mutableIntStateOf(0)
    val revision: Int get() = _revision.intValue
    private fun bump() { _revision.intValue++ }

    /** 当前视频播完后是否自动切到下一条（关闭则停在结束帧）。 */
    var autoPlayNext: Boolean
        get() = prefs.getBoolean(KEY_AUTO_PLAY_NEXT, true)
        set(value) { prefs.edit().putBoolean(KEY_AUTO_PLAY_NEXT, value).apply(); bump() }

    /** 默认清晰度 qn，0 表示自动（由平台本次下发档位决定）。 */
    var defaultQuality: Int
        get() = prefs.getInt(KEY_DEFAULT_QUALITY, 0)
        set(value) { prefs.edit().putInt(KEY_DEFAULT_QUALITY, value).apply(); bump() }

    var danmakuEnabled: Boolean
        get() = prefs.getBoolean(KEY_DANMAKU_ENABLED, true)
        set(value) { prefs.edit().putBoolean(KEY_DANMAKU_ENABLED, value).apply(); bump() }

    /** 弹幕整体不透明度，0.4..1.0。 */
    var danmakuOpacity: Float
        get() = prefs.getFloat(KEY_DANMAKU_OPACITY, 0.9f)
        set(value) { prefs.edit().putFloat(KEY_DANMAKU_OPACITY, value.coerceIn(0.4f, 1f)).apply(); bump() }

    /** 弹幕显示行数，2..6。 */
    var danmakuLines: Int
        get() = prefs.getInt(KEY_DANMAKU_LINES, 4)
        set(value) { prefs.edit().putInt(KEY_DANMAKU_LINES, value.coerceIn(2, 6)).apply(); bump() }

    /** 是否提前解析下一条视频的播放地址（抖音式无缝切页）。 */
    var preloadEnabled: Boolean
        get() = prefs.getBoolean(KEY_PRELOAD, true)
        set(value) { prefs.edit().putBoolean(KEY_PRELOAD, value).apply(); bump() }

    /** 本地观看进度：以 bvid 为键保存上次播放位置（毫秒），最多保留最近 200 条。 */
    fun savedProgress(bvid: String): Long {
        if (bvid.isBlank()) return 0L
        return progressEntries().firstOrNull { it.first == bvid }?.second ?: 0L
    }

    fun saveProgress(bvid: String, positionMs: Long) {
        if (bvid.isBlank()) return
        val next = (listOf(bvid to positionMs) + progressEntries().filter { it.first != bvid }).take(200)
        prefs.edit().putString(KEY_PROGRESS, next.joinToString("|") { "${it.first}:${it.second}" }).apply()
    }

    /** 本地观看记录（按最近观看排序），供「本地观看记录」刷流使用。 */
    fun progressEntries(): List<Pair<String, Long>> =
        prefs.getString(KEY_PROGRESS, "").orEmpty()
            .split("|")
            .mapNotNull { entry ->
                val parts = entry.split(":")
                val bvid = parts.getOrNull(0).orEmpty()
                val ms = parts.getOrNull(1)?.toLongOrNull() ?: return@mapNotNull null
                if (bvid.isEmpty()) null else bvid to ms
            }

    fun searchHistory(): List<String> {
        val raw = prefs.getString(KEY_SEARCH_HISTORY, "").orEmpty()
        return if (raw.isEmpty()) emptyList() else raw.split(SEP).filter { it.isNotEmpty() }
    }

    fun addSearchHistory(keyword: String) {
        val clean = keyword.trim()
        if (clean.isEmpty()) return
        val next = (listOf(clean) + searchHistory().filter { it != clean }).take(12)
        prefs.edit().putString(KEY_SEARCH_HISTORY, next.joinToString(SEP)).apply()
    }

    fun removeSearchHistory(keyword: String) {
        val next = searchHistory().filter { it != keyword }
        prefs.edit().putString(KEY_SEARCH_HISTORY, next.joinToString(SEP)).apply()
    }

    fun clearSearchHistory() {
        prefs.edit().remove(KEY_SEARCH_HISTORY).apply()
    }

    private companion object {
        const val KEY_AUTO_PLAY_NEXT = "auto_play_next"
        const val KEY_DEFAULT_QUALITY = "default_quality"
        const val KEY_DANMAKU_ENABLED = "danmaku_enabled"
        const val KEY_DANMAKU_OPACITY = "danmaku_opacity"
        const val KEY_DANMAKU_LINES = "danmaku_lines"
        const val KEY_SEARCH_HISTORY = "search_history"
        const val KEY_PRELOAD = "preload_enabled"
        const val KEY_PROGRESS = "watch_progress"
        const val SEP = "\u0001"
    }
}
