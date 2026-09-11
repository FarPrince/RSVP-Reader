package io.github.farprince.rsvpreader.engine

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertThrows
import org.junit.jupiter.api.Test

/** Defaults and bounds for [RsvpSettings], including the v0.1.4 additions (pivot/offset/theme/accent/typeface). */
class RsvpSettingsTest {

    @Test
    fun `defaults match the established reader defaults`() {
        val settings = RsvpSettings()
        assertEquals(300, settings.wordsPerMinute)
        assertEquals(1, settings.chunkSize)
        assertEquals(AppTheme.SYSTEM, settings.theme)
        assertEquals(0.35, settings.pivotFraction)
        assertEquals(0.0, settings.readerOffsetFraction)
        assertEquals(0L, settings.accentArgb) // 0 = follow Material You / dynamic
        assertEquals("", settings.readerTypeface)
        assertEquals(false, settings.anchorFirstLetter)
    }

    @Test
    fun `pivotFraction outside 0_1 to 0_6 is rejected`() {
        assertThrows(IllegalArgumentException::class.java) { RsvpSettings(pivotFraction = 0.05) }
        assertThrows(IllegalArgumentException::class.java) { RsvpSettings(pivotFraction = 0.61) }
        RsvpSettings(pivotFraction = 0.1) // inclusive bound is fine
        RsvpSettings(pivotFraction = 0.6)
    }

    @Test
    fun `readerOffsetFraction outside minus0_4 to 0_4 is rejected`() {
        assertThrows(IllegalArgumentException::class.java) { RsvpSettings(readerOffsetFraction = -0.5) }
        assertThrows(IllegalArgumentException::class.java) { RsvpSettings(readerOffsetFraction = 0.5) }
        RsvpSettings(readerOffsetFraction = -0.4)
        RsvpSettings(readerOffsetFraction = 0.4)
    }

    @Test
    fun `AppTheme BLACK round trips through valueOf`() {
        assertEquals(AppTheme.BLACK, AppTheme.valueOf("BLACK"))
        assertEquals("BLACK", AppTheme.BLACK.name)
    }

    @Test
    fun `accentArgb of zero is a valid follow-dynamic-color sentinel`() {
        val settings = RsvpSettings(accentArgb = 0L)
        assertEquals(0L, settings.accentArgb)
    }
}
