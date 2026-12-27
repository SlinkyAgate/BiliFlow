package io.github.roc9579.biliflow.data.remote

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.net.URLEncoder
import java.security.MessageDigest

/**
 * WBI 签名器：按 Web 端公开机制组装 w_rid / wts。
 *
 * key 取自 /x/web-interface/nav 的 wbi_img（未登录也返回），每日轮换，故进程内缓存 12 小时。
 * 参考 BiliPai 的 WbiUtils：不默认注入 dm_img_* 风控指纹参数，避免污染 playurl 等敏感接口。
 */
class WbiSigner(private val api: BiliApiClient) {

    private val mutex = Mutex()
    private var mixinKey: String = ""
    private var fetchedAt: Long = 0L

    /** 返回可直接作为 encodedQuery 使用的完整查询串（含 w_rid）。 */
    suspend fun signQuery(params: Map<String, String>): String {
        val key = ensureKey()
        val raw = HashMap(params).apply {
            put("wts", (System.currentTimeMillis() / 1000L).toString())
        }
        val query = raw.toSortedMap().entries.joinToString("&") { (k, v) ->
            "$k=${encode(filterIllegalChars(v))}"
        }
        return "$query&w_rid=${md5(query + key)}"
    }

    private suspend fun ensureKey(): String = mutex.withLock {
        if (mixinKey.isNotEmpty() && System.currentTimeMillis() - fetchedAt < 12 * 60 * 60 * 1000L) {
            return@withLock mixinKey
        }
        val nav = api.getUnchecked(BiliEndpoints.NAV)
        val img = nav.optJSONObject("data")?.optJSONObject("wbi_img")
        val imgKey = fileName(img?.optString("img_url").orEmpty())
        val subKey = fileName(img?.optString("sub_url").orEmpty())
        if (imgKey.isEmpty() || subKey.isEmpty()) return@withLock mixinKey
        mixinKey = mixin(imgKey + subKey)
        fetchedAt = System.currentTimeMillis()
        mixinKey
    }

    private fun fileName(url: String): String = url
        .substringAfterLast('/')
        .substringBefore('.')

    private fun mixin(orig: String): String = buildString {
        MIXIN_KEY_ENC_TAB.forEach { i -> if (i < orig.length) append(orig[i]) }
    }.take(32)

    private fun filterIllegalChars(value: String): String = value.replace(Regex("[!'()*]"), "")

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")
        .replace("+", "%20")
        .replace("*", "%2A")
        .replace("%7E", "~")

    private fun md5(value: String): String = MessageDigest.getInstance("MD5")
        .digest(value.toByteArray())
        .joinToString("") { "%02x".format(it) }

    private companion object {
        val MIXIN_KEY_ENC_TAB = intArrayOf(
            46, 47, 18, 2, 53, 8, 23, 32, 15, 50, 10, 31, 58, 3, 45, 35,
            27, 43, 5, 49, 33, 9, 42, 19, 29, 28, 14, 39, 12, 38, 41, 13,
            37, 48, 7, 16, 24, 55, 40, 61, 26, 17, 0, 1, 60, 51, 30, 4,
            22, 25, 54, 21, 56, 59, 6, 63, 57, 62, 11, 36, 20, 34, 44, 52
        )
    }
}
