package io.github.roc9579.biliflow.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URLDecoder

/**
 * 扫码登录：仅使用 Web 端公开的二维码申请 / 轮询接口。
 *
 * 参考 BiliPai 的「授权请求与普通请求隔离」实践：这里只访问 passport.bilibili.com
 * 的两个固定路径，凭据只从官方响应（Set-Cookie / 回调 url）解析后交给 CredentialStore，
 * 不代登录、不代理身份验证、不做任何风控规避。
 */
class QrLoginClient(
    private val api: BiliApiClient,
    private val credentials: CredentialStore
) {
    suspend fun generate(): QrTicket = withContext(Dispatchers.IO) {
        val data = api.get(BiliEndpoints.QR_GENERATE, base = BiliEndpoints.PASSPORT)
            .optJSONObject("data")
        QrTicket(data?.optString("url").orEmpty(), data?.optString("qrcode_key").orEmpty())
    }

    suspend fun poll(ticket: QrTicket): QrStatus = withContext(Dispatchers.IO) {
        val (cookies, json) = api.raw(
            BiliEndpoints.QR_POLL,
            mapOf("qrcode_key" to ticket.key),
            BiliEndpoints.PASSPORT
        )
        val data = json.optJSONObject("data") ?: return@withContext QrStatus.WAITING
        when (data.optInt("code", -1)) {
            0 -> {
                storeCredentials(cookies, data.optString("url"))
                QrStatus.SUCCESS
            }
            86038 -> QrStatus.EXPIRED
            86090 -> QrStatus.SCANNED
            else -> QrStatus.WAITING
        }
    }

    private fun storeCredentials(setCookies: List<String>, callbackUrl: String) {
        val values = HashMap<String, String>()
        setCookies.forEach { header ->
            header.split(';').forEach { part ->
                val pair = part.trim()
                val eq = pair.indexOf('=')
                if (eq > 0) values[pair.substring(0, eq)] = pair.substring(eq + 1)
            }
        }
        val query = callbackUrl.substringAfter('?', "")
        query.split('&').forEach { pair ->
            val eq = pair.indexOf('=')
            if (eq > 0) {
                val key = pair.substring(0, eq)
                try {
                    values[key] = URLDecoder.decode(pair.substring(eq + 1), "UTF-8")
                } catch (e: Exception) {
                    values[key] = pair.substring(eq + 1)
                }
            }
        }
        credentials.saveLogin(
            values["SESSDATA"].orEmpty(),
            values["bili_jct"].orEmpty(),
            values["DedeUserID"].orEmpty()
        )
    }
}

data class QrTicket(val url: String, val key: String)

enum class QrStatus { WAITING, SCANNED, EXPIRED, SUCCESS }
