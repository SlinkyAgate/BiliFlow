package io.github.roc9579.biliflow.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.util.zip.Deflater

class DanmakuXmlParserTest {

    private val xml = """
        <?xml version="1.0" encoding="UTF-8"?><i>
        <chatserver>chat.bilibili.com</chatserver><chatid>123</chatid>
        <d p="1.500,1,25,16777215,1798000000,0,hash,1001,10">前方高能</d>
        <d p="3.250,5,18,16711680,1798000001,0,hash,1002,10">顶部 &amp; 字幕</d>
        <d p="4.000,4,36,65280,1798000002,0,hash,1003,10">底部&lt;弹幕&gt;</d>
        <d p="5.000,7,25,16777215,1798000003,0,hash,1004,10">高级弹幕不渲染</d>
        <d p="6.000,1,25,16777215,1798000004,0,hash,1005,10"></d>
        </i>
    """.trimIndent()

    /** 模拟服务端 Content-Encoding: deflate 的 raw deflate 响应。 */
    private fun deflate(text: String): ByteArray {
        val deflater = Deflater(Deflater.DEFAULT_COMPRESSION, true)
        deflater.setInput(text.toByteArray(Charsets.UTF_8))
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(512)
        while (!deflater.finished()) {
            val n = deflater.deflate(buffer)
            out.write(buffer, 0, n)
        }
        deflater.end()
        return out.toByteArray()
    }

    @Test
    fun decodesRawDeflateAndParsesFields() {
        val decoded = DanmakuXmlParser.decode(deflate(xml))
        assertTrue(decoded.contains("<i>"))
        val items = DanmakuXmlParser.parse(decoded)
        assertEquals(3, items.size)
        assertEquals(1.5f, items[0].timeSec, 0.001f)
        assertEquals(1, items[0].mode)
        assertEquals(25, items[0].fontSize)
        assertEquals(0xFFFFFF, items[0].color)
        assertEquals("前方高能", items[0].text)
    }

    @Test
    fun unescapesEntitiesAndKeepsTopBottomModes() {
        val items = DanmakuXmlParser.parse(xml)
        assertEquals("顶部 & 字幕", items[1].text)
        assertEquals(5, items[1].mode)
        assertEquals("底部<弹幕>", items[2].text)
        assertEquals(4, items[2].mode)
        assertEquals(36, items[2].fontSize)
        assertEquals(65280, items[2].color)
    }

    @Test
    fun skipsAdvancedModeEmptyTextAndShortPAttribute() {
        val items = DanmakuXmlParser.parse(xml)
        assertEquals(listOf("前方高能", "顶部 & 字幕", "底部<弹幕>"), items.map { it.text })
        assertTrue(DanmakuXmlParser.parse("<i><d p=\"1,1,25\">缺字段</d></i>").isEmpty())
        assertTrue(DanmakuXmlParser.decode(ByteArray(0)).isEmpty() || DanmakuXmlParser.parse(DanmakuXmlParser.decode(ByteArray(0))).isEmpty())
    }
}
