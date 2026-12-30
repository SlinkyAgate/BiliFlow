package io.github.roc9579.biliflow.data

import android.content.Context
import androidx.compose.runtime.mutableIntStateOf
import io.github.roc9579.biliflow.ui.feed.GestureBehavior
import io.github.roc9579.biliflow.ui.feed.GestureConfig
import io.github.roc9579.biliflow.ui.feed.GestureSlot

/**
 * 本地偏好设置：只保存展示与播放偏好、播放续播进度与搜索历史，不含任何账号凭据，不上传。
 * 观看记录统一由官方历史接口维护，本机只保留用于续播的播放位置（非历史列表）。
 */
class SettingsStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("biliflow_settings", Context.MODE_PRIVATE)

    init {
        // 旧版本曾在本机缓存「本地观看记录」元数据；该功能已移除，顺手清理遗留数据
        prefs.edit().remove(KEY_LEGACY_WATCHED).apply()
    }

    /** 偏好变更版本号：Compose 界面读取它即可在设置变更后自动重组，不必把 SharedPreferences 变成 Flow。 */
    private val _revision = mutableIntStateOf(0)
    val revision: Int get() = _revision.intValue
    private fun bump() { _revision.intValue++ }

    /** 当前视频播完后是否自动切到下一条（关闭则停在结束帧）。 */
    var autoPlayNext: Boolean
        get() = prefs.getBoolean(KEY_AUTO_PLAY_NEXT, true)
        set(value) { prefs.edit().putBoolean(KEY_AUTO_PLAY_NEXT, value).apply(); bump() }

    /** 画中画小窗：默认关闭，仅在用户于设置中主动开启后离开应用才进入小窗。 */
    var pipEnabled: Boolean
        get() = prefs.getBoolean(KEY_PIP_ENABLED, false)
        set(value) { prefs.edit().putBoolean(KEY_PIP_ENABLED, value).apply(); bump() }

    /** 切到后台是否继续播放：默认关闭，离开应用立即暂停；由用户在设置中主动开启。 */
    var backgroundPlayEnabled: Boolean
        get() = prefs.getBoolean(KEY_BACKGROUND_PLAY, false)
        set(value) { prefs.edit().putBoolean(KEY_BACKGROUND_PLAY, value).apply(); bump() }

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

    /** 是否提前预载后续视频的播放地址与开头缓冲（抖音式无缝切页）。 */
    var preloadEnabled: Boolean
        get() = prefs.getBoolean(KEY_PRELOAD, true)
        set(value) { prefs.edit().putBoolean(KEY_PRELOAD, value).apply(); bump() }

    /** 提前预载的视频数量（1..8 条，默认 3 条），滑到时直接命中本地缓存。 */
    var preloadCount: Int
        get() = prefs.getInt(KEY_PRELOAD_COUNT, DEFAULT_PRELOAD_COUNT)
            .coerceIn(MIN_PRELOAD_COUNT, MAX_PRELOAD_COUNT)
        set(value) {
            prefs.edit().putInt(
                KEY_PRELOAD_COUNT,
                value.coerceIn(MIN_PRELOAD_COUNT, MAX_PRELOAD_COUNT)
            ).apply()
            bump()
        }

    /** 流畅模式：默认开启，关闭液态玻璃折射与复杂视差效果，只保留最基本的过渡动画。 */
    var smoothMode: Boolean
        get() = prefs.getBoolean(KEY_SMOOTH_MODE, DEFAULT_SMOOTH_MODE)
        set(value) { prefs.edit().putBoolean(KEY_SMOOTH_MODE, value).apply(); bump() }

    /** 媒体磁盘缓存上限（MB，支持 256MB–10GB，默认 512MB）。 */
    var mediaCacheMaxMb: Int
        get() = prefs.getInt(KEY_MEDIA_CACHE_MAX_MB, DEFAULT_CACHE_MB)
            .coerceIn(MIN_CACHE_MB, MAX_CACHE_MB)
        set(value) {
            prefs.edit().putInt(
                KEY_MEDIA_CACHE_MAX_MB,
                value.coerceIn(MIN_CACHE_MB, MAX_CACHE_MB)
            ).apply()
            bump()
        }

    /** 读取指定手势槽位的自定义行为。 */
    fun gestureBehavior(slot: GestureSlot): GestureBehavior {
        val raw = prefs.getString(KEY_GESTURE_PREFIX + slot.key, null)
        val parsed = GestureBehavior.fromNameOrDefault(raw, slot.defaultBehavior)
        return if (!slot.supportsSpeedBoost && parsed.longPressOnly) slot.defaultBehavior else parsed
    }

    /** 保存指定手势槽位的自定义行为。 */
    fun setGestureBehavior(slot: GestureSlot, behavior: GestureBehavior) {
        val safe = if (!slot.supportsSpeedBoost && behavior.longPressOnly) slot.defaultBehavior else behavior
        prefs.edit().putString(KEY_GESTURE_PREFIX + slot.key, safe.name).apply()
        bump()
    }

    /** 当前完整的 9 槽位自定义手势配置。 */
    fun gestureConfig(): GestureConfig = GestureConfig(
        GestureSlot.entries.associateWith { gestureBehavior(it) }
    )

    /** 一键恢复全部手势为默认行为。 */
    fun resetGestures() {
        val editor = prefs.edit()
        GestureSlot.entries.forEach { editor.remove(KEY_GESTURE_PREFIX + it.key) }
        editor.apply()
        bump()
    }

    /** 仅在 WiFi 下预加载（避免消耗移动数据）。 */
    var wifiOnlyPreload: Boolean
        get() = prefs.getBoolean(KEY_WIFI_ONLY_PRELOAD, false)
        set(value) { prefs.edit().putBoolean(KEY_WIFI_ONLY_PRELOAD, value).apply(); bump() }

    /** 默认启动来源：RECOMMEND / TRENDING / FOLLOWING。 */
    var defaultSource: String
        get() = prefs.getString(KEY_DEFAULT_SOURCE, "RECOMMEND") ?: "RECOMMEND"
        set(value) { prefs.edit().putString(KEY_DEFAULT_SOURCE, value).apply(); bump() }

    /** 记住上次倍速并在下次启动恢复。 */
    var rememberSpeed: Boolean
        get() = prefs.getBoolean(KEY_REMEMBER_SPEED, false)
        set(value) { prefs.edit().putBoolean(KEY_REMEMBER_SPEED, value).apply(); bump() }

    /** 记忆播放：记住视频上次观看位置并在再次进入或滑回时续播；关闭后每次从头播放。 */
    var rememberProgress: Boolean
        get() = prefs.getBoolean(KEY_REMEMBER_PROGRESS, true)
        set(value) { prefs.edit().putBoolean(KEY_REMEMBER_PROGRESS, value).apply(); bump() }

    var lastSpeed: Float
        get() = prefs.getFloat(KEY_LAST_SPEED, 1f)
        set(value) { prefs.edit().putFloat(KEY_LAST_SPEED, value).apply(); bump() }

    /** 定时关闭（分钟）：0 关闭 / 15 / 30 / 60。 */
    var sleepTimerMinutes: Int
        get() = prefs.getInt(KEY_SLEEP_TIMER, 0)
        set(value) { prefs.edit().putInt(KEY_SLEEP_TIMER, value).apply(); bump() }

    /** 弹幕屏蔽等级：0 不屏蔽 / 1 屏蔽固定弹幕 / 2 屏蔽固定与彩色弹幕。 */
    var danmakuBlockLevel: Int
        get() = prefs.getInt(KEY_DM_BLOCK_LEVEL, 0)
        set(value) { prefs.edit().putInt(KEY_DM_BLOCK_LEVEL, value.coerceIn(0, 2)).apply(); bump() }

    /** 弹幕屏蔽词，逗号分隔。 */
    var danmakuBlockWords: String
        get() = prefs.getString(KEY_DM_BLOCK_WORDS, "") ?: ""
        set(value) { prefs.edit().putString(KEY_DM_BLOCK_WORDS, value).apply(); bump() }

    fun blockWords(): List<String> = danmakuBlockWords
        .split(',', '，', '\n')
        .map { it.trim() }
        .filter { it.isNotEmpty() }

    private val progressLock = Any()
    private var progressCache: LinkedHashMap<String, Long>? = null

    private fun ensureProgressCacheLocked(): LinkedHashMap<String, Long> {
        progressCache?.let { return it }
        val loaded = LinkedHashMap<String, Long>()
        prefs.getString(KEY_PROGRESS, "").orEmpty()
            .split("|")
            .forEach { entry ->
                val sep = entry.indexOf(':')
                if (sep > 0) {
                    val bvid = entry.substring(0, sep)
                    val ms = entry.substring(sep + 1).toLongOrNull()
                    if (bvid.isNotEmpty() && ms != null) loaded[bvid] = ms
                }
            }
        progressCache = loaded
        return loaded
    }

    /** 本地续播进度：以 bvid 为键保存上次播放位置（毫秒），最多保留最近 200 条（内存 O(1) 命中，避免滑页在主线程重复拆串）。 */
    fun savedProgress(bvid: String): Long {
        if (bvid.isBlank()) return 0L
        return synchronized(progressLock) { ensureProgressCacheLocked()[bvid] ?: 0L }
    }

    fun saveProgress(bvid: String, positionMs: Long) {
        if (bvid.isBlank()) return
        val serialized = synchronized(progressLock) {
            val map = ensureProgressCacheLocked()
            val updated = LinkedHashMap<String, Long>(minOf(map.size + 1, 200))
            updated[bvid] = positionMs
            for ((key, value) in map) {
                if (key == bvid) continue
                if (updated.size >= 200) break
                updated[key] = value
            }
            progressCache = updated
            updated.entries.joinToString("|") { "${it.key}:${it.value}" }
        }
        prefs.edit().putString(KEY_PROGRESS, serialized).apply()
    }

    /** 续播进度条目（按最近播放排序）。 */
    fun progressEntries(): List<Pair<String, Long>> = synchronized(progressLock) {
        ensureProgressCacheLocked().entries.map { it.key to it.value }
    }

    fun searchHistory(): List<String> {
        val raw = prefs.getString(KEY_SEARCH_HISTORY, "").orEmpty()
        return if (raw.isEmpty()) emptyList() else raw.split(SEP).filter { it.isNotEmpty() }
    }

    fun addSearchHistory(keyword: String) {
        val clean = keyword.trim()
        if (clean.isEmpty()) return
        // 固定上限 8 条并去重，避免历史列表随使用无限增长
        val next = (listOf(clean) + searchHistory().filter { it != clean }).take(8)
        prefs.edit().putString(KEY_SEARCH_HISTORY, next.joinToString(SEP)).apply()
    }

    fun removeSearchHistory(keyword: String) {
        val next = searchHistory().filter { it != keyword }
        prefs.edit().putString(KEY_SEARCH_HISTORY, next.joinToString(SEP)).apply()
    }

    fun clearSearchHistory() {
        prefs.edit().remove(KEY_SEARCH_HISTORY).apply()
    }

    companion object {
        /** 默认清晰度特殊值：优先选择平台本次实际下发的最高可用画质。 */
        const val QUALITY_HIGHEST = -1
        const val MIN_PRELOAD_COUNT = 1
        const val MAX_PRELOAD_COUNT = 8
        const val DEFAULT_PRELOAD_COUNT = 3
        const val MIN_CACHE_MB = 256
        const val MAX_CACHE_MB = 10 * 1024
        const val DEFAULT_CACHE_MB = 512
        const val DEFAULT_SMOOTH_MODE = true

        private const val KEY_AUTO_PLAY_NEXT = "auto_play_next"
        private const val KEY_PIP_ENABLED = "pip_enabled"
        private const val KEY_BACKGROUND_PLAY = "background_play_enabled"
        private const val KEY_DEFAULT_QUALITY = "default_quality"
        private const val KEY_DANMAKU_ENABLED = "danmaku_enabled"
        private const val KEY_DANMAKU_OPACITY = "danmaku_opacity"
        private const val KEY_DANMAKU_LINES = "danmaku_lines"
        private const val KEY_SEARCH_HISTORY = "search_history"
        private const val KEY_PRELOAD = "preload_enabled"
        private const val KEY_PRELOAD_COUNT = "preload_count"
        private const val KEY_SMOOTH_MODE = "smooth_mode"
        private const val KEY_MEDIA_CACHE_MAX_MB = "media_cache_max_mb"
        private const val KEY_GESTURE_PREFIX = "gesture_slot_"
        private const val KEY_WIFI_ONLY_PRELOAD = "wifi_only_preload"
        private const val KEY_DEFAULT_SOURCE = "default_source"
        private const val KEY_REMEMBER_SPEED = "remember_speed"
        private const val KEY_REMEMBER_PROGRESS = "remember_progress"
        private const val KEY_LAST_SPEED = "last_speed"
        private const val KEY_SLEEP_TIMER = "sleep_timer"
        private const val KEY_DM_BLOCK_LEVEL = "dm_block_level"
        private const val KEY_DM_BLOCK_WORDS = "dm_block_words"
        private const val KEY_LEGACY_WATCHED = "watched_videos"
        private const val KEY_PROGRESS = "watch_progress"
        private const val SEP = "\u0001"
    }
}
