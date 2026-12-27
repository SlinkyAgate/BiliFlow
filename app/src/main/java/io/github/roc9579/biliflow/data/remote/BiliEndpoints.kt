package io.github.roc9579.biliflow.data.remote

/**
 * B 站 Web 端公开接口集中管理。
 *
 * 只登记浏览器正常访问会用到的公开路径，不含 App 私有签名、grpc 私有协议、
 * 风控绕过、付费内容或会员清晰度相关能力；接口变动时只需维护这一处。
 */
object BiliEndpoints {
    const val API = "https://api.bilibili.com"
    const val PASSPORT = "https://passport.bilibili.com"

    const val NAV = "/x/web-interface/nav"
    const val FINGER_SPI = "/x/frontend/finger/spi"
    const val RCMD = "/x/web-interface/wbi/index/top/feed/rcmd"
    const val POPULAR = "/x/web-interface/popular"
    const val VIEW = "/x/web-interface/view"
    const val PLAYURL = "/x/player/wbi/playurl"
    const val REPLY = "/x/v2/reply"
    const val REPLY_ADD = "/x/v2/reply/add"
    const val ARCHIVE_LIKE = "/x/web-interface/archive/like"
    /** Web 播放器正常访问的公开弹幕列表（deflate 压缩 XML），只读、免登录。 */
    const val DM_LIST = "/x/v1/dm/list.so"
    const val DYNAMIC_FEED_ALL = "/x/polymer/web-dynamic/v1/feed/all"
    const val QR_GENERATE = "/x/passport-login/web/qrcode/generate"
    const val QR_POLL = "/x/passport-login/web/qrcode/poll"

    /** 桌面浏览器 UA；与 Web 端正常访问保持一致，不伪装官方 App。 */
    const val UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Safari/537.36"
    const val REFERER = "https://www.bilibili.com/"
    const val ORIGIN = "https://www.bilibili.com"
}
