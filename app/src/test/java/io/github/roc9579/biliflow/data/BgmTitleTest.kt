package io.github.roc9579.biliflow.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BgmTitleTest {
    @Test
    fun extractsTitleFromOfficialBgmTag() {
        assertEquals("Never gonna give you up", extractBgmTitle("发现《Never gonna give you up》"))
        assertEquals("Other Side", extractBgmTitle("发现《Other Side》"))
    }

    @Test
    fun fallsBackToRawNameWithoutBrackets() {
        assertEquals("Original Sound", extractBgmTitle("Original Sound"))
        assertEquals("原声", extractBgmTitle("发现原声"))
    }

    @Test
    fun blankReturnsNull() {
        assertNull(extractBgmTitle(null))
        assertNull(extractBgmTitle("   "))
        assertNull(extractBgmTitle("发现"))
    }
}
