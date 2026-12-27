package io.github.roc9579.biliflow.data.remote

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 设备指纹：调用 Web 端公开的 /x/frontend/finger/spi 获取 buvid3 / buvid4 并本地缓存。
 *
 * 这是浏览器正常访问也会走的公开流程，不伪造指纹、不激活私有风控接口。
 * 参考 BiliPai 的 BuvidManager 把设备标识与凭据一起长期保存的思路。
 */
class BuvidProvider(
    private val api: BiliApiClient,
    private val credentials: CredentialStore
) {
    private val mutex = Mutex()

    suspend fun ensure() = mutex.withLock {
        if (credentials.hasBuvid()) return@withLock
        val data = api.get(BiliEndpoints.FINGER_SPI).optJSONObject("data") ?: return@withLock
        credentials.saveBuvid(
            data.optString("b_3"),
            data.optString("b_4")
        )
    }
}
