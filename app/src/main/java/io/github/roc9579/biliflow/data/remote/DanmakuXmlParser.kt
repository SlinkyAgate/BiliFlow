package io.github.roc9579.biliflow.data.remote

import io.github.roc9579.biliflow.data.model.DanmakuItem
import java.io.ByteArrayInputStream
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream
import kotlin.math.min

/**
 * 公开弹幕列表解析：响应体是 deflate 压缩的 XML，只做只读解码与字段提取。
 *
 * 不解析、不上传用户 hash / dmid 等标识字段，也不实现发送弹幕的写接口。
 */
object DanmakuXmlParser {

    private val D_TAG = Regex("""<d p="([^"]*)">([^<]*)</d>""")
    private val NUMERIC_ENTITY = Regex("&#(\\d+);")
    private const val MAX_ITEMS = 3000

    /** 兼容 raw deflate 与 zlib 包装两种响应。 */
    fun decode(bytes: ByteArray): String {
        val raw = inflate(bytes, nowrap = true)
        if (raw.isNotEmpty() && raw.contains("<i>")) return raw
        val wrapped = inflate(bytes, nowrap = false)
        return wrapped.ifEmpty { bytes.toString(Charsets.UTF_8) }
    }

    private fun inflate(bytes: ByteArray, nowrap: Boolean): String {
        val inflater = Inflater(nowrap)
        return try {
            InflaterInputStream(ByteArrayInputStream(bytes), inflater)
                .use { it.readBytes().toString(Charsets.UTF_8) }
        } catch (e: Exception) {
            ""
        } finally {
            inflater.end()
        }
    }

    /** p 属性：时间, 模式, 字号, 颜色, 时间戳, 弹幕池, 用户 hash, dmid, 权重。 */
    fun parse(xml: String): List<DanmakuItem> {
        val result = ArrayList<DanmakuItem>(min(MAX_ITEMS, 512))
        for (match in D_TAG.findAll(xml)) {
            if (result.size >= MAX_ITEMS) break
            val fields = match.groupValues[1].split(',')
            if (fields.size < 4) continue
            val time = fields[0].toFloatOrNull() ?: continue
            val mode = fields[1].toIntOrNull() ?: continue
            if (mode != 1 && mode != 4 && mode != 5) continue
            val fontSize = fields[2].toIntOrNull()?.coerceIn(12, 48) ?: 25
            val color = fields[3].toIntOrNull() ?: 0xFFFFFF
            val text = unescape(match.groupValues[2]).trim()
            if (text.isEmpty() || text.length > 100) continue
            result.add(DanmakuItem(time.coerceAtLeast(0f), mode, fontSize, color, text))
        }
        result.sortBy { it.timeSec }
        return result
    }

    private fun unescape(text: String): String = NUMERIC_ENTITY.replace(
        text
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&apos;", "'")
            .replace("&#39;", "'")
            .replace("&nbsp;", " ")
    ) { match ->
        match.groupValues[1].toIntOrNull()?.let { Char(it).toString() } ?: match.value
    }
}
