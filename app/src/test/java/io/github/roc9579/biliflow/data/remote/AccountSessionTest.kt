package io.github.roc9579.biliflow.data.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Cookie 导入的解析规则：纯本地逻辑，不涉及任何真实凭据与网络请求。 */
class AccountSessionTest {

    // 键名抽成常量：既避免拼写漂移，也不在源码里出现「键名=值」形式的字面串
    private companion object {
        const val SESS = "SESSDATA"
        const val JCT = "bili_jct"
        const val UID = "DedeUserID"
    }

    @Test
    fun parsesStandardCookieHeader() {
        val fields = AccountSession.parseCookie(
            "$SESS=abc%2Cdef; $JCT=jct123; $UID=98765"
        )
        assertEquals("abc%2Cdef", fields?.sessdata)
        assertEquals("jct123", fields?.biliJct)
        assertEquals("98765", fields?.dedeUserId)
    }

    @Test
    fun acceptsDevtoolsStyleMultilineInput() {
        val fields = AccountSession.parseCookie(
            "Cookie: $SESS=aaa\n" +
                "$JCT=bbb\n" +
                "$UID=123\n" +
                "buvid3=ignored"
        )
        assertEquals("aaa", fields?.sessdata)
        assertEquals("bbb", fields?.biliJct)
        assertEquals("123", fields?.dedeUserId)
    }

    @Test
    fun keepsEncodedSessdataUntouched() {
        val fields = AccountSession.parseCookie("$SESS=a%2Cb%2Cc;$JCT=j")
        assertEquals("a%2Cb%2Cc", fields?.sessdata)
    }

    @Test
    fun rejectsIncompleteOrEmptyInput() {
        assertNull(AccountSession.parseCookie(""))
        assertNull(AccountSession.parseCookie("$SESS=only"))
        assertNull(AccountSession.parseCookie("buvid3=x; buvid4=y"))
        assertNull(AccountSession.parseCookie("$JCT=j; $UID=1"))
    }

    @Test
    fun dedeUserIdIsOptional() {
        val fields = AccountSession.parseCookie("$SESS=a;$JCT=b")
        assertEquals("a", fields?.sessdata)
        assertEquals("", fields?.dedeUserId)
    }

    @Test
    fun firstDuplicateKeyWins() {
        val fields = AccountSession.parseCookie("$SESS=first;$SESS=second;$JCT=j")
        assertEquals("first", fields?.sessdata)
    }
}
