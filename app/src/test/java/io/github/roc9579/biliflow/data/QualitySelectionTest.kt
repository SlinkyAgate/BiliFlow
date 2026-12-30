package io.github.roc9579.biliflow.data

import org.junit.Assert.assertEquals
import org.junit.Test

class QualitySelectionTest {
    @Test
    fun highestQualityPicksMaximumAvailableStream() {
        assertEquals(120, pickQuality(SettingsStore.QUALITY_HIGHEST, setOf(16, 32, 64, 80, 112, 120)))
        assertEquals(80, pickQuality(SettingsStore.QUALITY_HIGHEST, setOf(16, 32, 64, 80)))
        assertEquals(32, pickQuality(SettingsStore.QUALITY_HIGHEST, setOf(16, 32)))
        assertEquals(80, pickQuality(SettingsStore.QUALITY_HIGHEST, emptySet()))
    }

    @Test
    fun specificQualityMatchesOrFallsBackWithinAvailableSet() {
        assertEquals(64, pickQuality(64, setOf(16, 32, 64, 80)))
        assertEquals(64, pickQuality(80, setOf(16, 32, 64)))
        assertEquals(32, pickQuality(16, setOf(32, 64)))
        assertEquals(64, pickQuality(64, emptySet()))
    }
}
