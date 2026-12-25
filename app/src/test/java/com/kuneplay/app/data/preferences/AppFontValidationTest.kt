package com.kuneplay.app.data.preferences

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppFontValidationTest {

    @Test
    fun rejectsUnsupportedExtensions() {
        val fakeZip = byteArrayOf(0x50, 0x4B, 0x03, 0x04, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0)
        val res = FontFileValidator.validateBytes("font_backup.zip", fakeZip)
        assertTrue(res is FontFileValidator.ValidationResult.Invalid)
    }

    @Test
    fun rejectsInvalidMagicBytesEvenWithTtfExtension() {
        val fakeBytes = "NOT_A_REAL_FONT_FILE_HEADER".toByteArray()
        val res = FontFileValidator.validateBytes("broken.ttf", fakeBytes)
        assertTrue(res is FontFileValidator.ValidationResult.Invalid)
    }

    @Test
    fun acceptsValidTrueTypeStaticHeader() {
        val ttf = byteArrayOf(0x00, 0x01, 0x00, 0x00, 0x00, 0x01, 0, 0, 0, 0, 0, 0) +
            "head".toByteArray(Charsets.US_ASCII) + ByteArray(16)
        val res = FontFileValidator.validateBytes("My-Custom_Font.ttf", ttf)
        assertTrue(res is FontFileValidator.ValidationResult.Valid)
        val valid = res as FontFileValidator.ValidationResult.Valid
        assertEquals("ttf", valid.extension)
        assertTrue(valid.isSingleWeight)
    }

    @Test
    fun detectsVariableFontWithFvarTable() {
        val otf = "OTTO".toByteArray(Charsets.US_ASCII) +
            byteArrayOf(0x00, 0x01, 0, 0, 0, 0, 0, 0) +
            "fvar".toByteArray(Charsets.US_ASCII) + ByteArray(16)
        val res = FontFileValidator.validateBytes("Geist-VF.otf", otf)
        assertTrue(res is FontFileValidator.ValidationResult.Valid)
        assertFalse((res as FontFileValidator.ValidationResult.Valid).isSingleWeight)
    }

    @Test
    fun cleansDisplayNamesSafely() {
        assertEquals("Atkinson Hyperlegible Regular", FontFileValidator.cleanDisplayName("Atkinson_Hyperlegible-Regular.ttf"))
        assertEquals("Custom Font", FontFileValidator.cleanDisplayName(".ttf"))
    }
}
