package blbl.cat3399.aerial.ui

import blbl.cat3399.aerial.glass.ImageCacheCleaner
import blbl.cat3399.core.device.DeviceTier
import blbl.cat3399.omni.OmniPerformanceProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class V12InfraTest {

    @Test
    fun localeHelper_defaultsToZhHkAndNeverFallsBackToZhCn() {
        assertEquals(LocaleHelper.LANG_ZH_HK, LocaleHelper.DEFAULT_LANGUAGE)
        assertEquals(LocaleHelper.LANG_ZH_HK, LocaleHelper.normalizeLanguageTag(null))
        assertEquals(LocaleHelper.LANG_ZH_HK, LocaleHelper.normalizeLanguageTag(""))
        assertEquals(LocaleHelper.LANG_ZH_HK, LocaleHelper.normalizeLanguageTag("   "))
        assertEquals(LocaleHelper.LANG_ZH_HK, LocaleHelper.normalizeLanguageTag("fr-FR"))
        assertEquals(LocaleHelper.LANG_ZH_HK, LocaleHelper.normalizeLanguageTag("ja"))
        assertEquals(LocaleHelper.LANG_ZH_HK, LocaleHelper.normalizeLanguageTag("zh_HK"))
        assertEquals(LocaleHelper.LANG_ZH_HK, LocaleHelper.normalizeLanguageTag("zh-Hant-HK"))
    }

    @Test
    fun localeHelper_mapsSupportedTagsAccurately() {
        assertEquals(LocaleHelper.LANG_ZH_TW, LocaleHelper.normalizeLanguageTag("zh-TW"))
        assertEquals(LocaleHelper.LANG_ZH_TW, LocaleHelper.normalizeLanguageTag("zh_Hant_TW"))
        assertEquals(LocaleHelper.LANG_ZH_CN, LocaleHelper.normalizeLanguageTag("zh-CN"))
        assertEquals(LocaleHelper.LANG_ZH_CN, LocaleHelper.normalizeLanguageTag("zh-Hans"))
        assertEquals(LocaleHelper.LANG_EN, LocaleHelper.normalizeLanguageTag("en"))
        assertEquals(LocaleHelper.LANG_EN, LocaleHelper.normalizeLanguageTag("en-US"))
        assertEquals("繁體中文（香港）", LocaleHelper.displayLabel("zh-HK"))
        assertEquals("繁體中文（台灣）", LocaleHelper.displayLabel("zh-TW"))
        assertEquals("简体中文", LocaleHelper.displayLabel("zh-CN"))
        assertEquals("English", LocaleHelper.displayLabel("en"))
    }

    @Test
    fun imageCacheCleaner_belowCapSweepsOnlyExpiredTempFiles() {
        val dir = Files.createTempDirectory("glasstv_img_cache_below_").toFile()
        try {
            val nowMs = 10_000_000_000L
            val cachedImg = File(dir, "abc123.img").apply {
                writeBytes(ByteArray(1024))
                setLastModified(nowMs - 48L * 60L * 60L * 1000L)
            }
            val freshTmp = File(dir, "fresh.tmp").apply {
                writeBytes(ByteArray(512))
                setLastModified(nowMs - 60_000L)
            }
            val staleTmp = File(dir, "stale.tmp").apply {
                writeBytes(ByteArray(512))
                setLastModified(nowMs - ImageCacheCleaner.STALE_TEMP_MAX_AGE_MS - 1_000L)
            }

            val res = ImageCacheCleaner.cleanDirectoryIfNeeded(
                dir = dir,
                maxBytes = 10_000L,
                nowMs = nowMs,
            )

            assertFalse(res.thresholdTriggered)
            assertEquals(1, res.deletedFiles)
            assertTrue(cachedImg.exists())
            assertTrue(freshTmp.exists())
            assertFalse(staleTmp.exists())
            assertEquals(1536L, res.bytesAfter)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun imageCacheCleaner_atOrAboveCapPurgesEntireDirectory() {
        val dir = Files.createTempDirectory("glasstv_img_cache_over_").toFile()
        try {
            File(dir, "a.img").writeBytes(ByteArray(2048))
            File(dir, "b.img").writeBytes(ByteArray(2048))

            val res = ImageCacheCleaner.cleanDirectoryIfNeeded(
                dir = dir,
                maxBytes = 4096L,
            )

            assertTrue(res.thresholdTriggered)
            assertEquals(2, res.deletedFiles)
            assertEquals(4096L, res.bytesBefore)
            assertEquals(0L, res.bytesAfter)
            assertEquals(4096L, res.freedBytes)
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun imageCacheCleaner_formatsUsageString() {
        val halfCap = 42L * 1024L * 1024L + 512L * 1024L
        assertEquals("42.5 MB / 200 MB", ImageCacheCleaner.formatUsage(halfCap))
        assertEquals("0.0 MB / 200 MB", ImageCacheCleaner.formatUsage(0L))
    }

    @Test
    fun omniPerformanceProfile_appliesTierPolicyCorrectly() {
        val pocket = OmniPerformanceProfile.fromTier(DeviceTier.POCKET_TV_2)
        assertTrue(pocket.isLowPowerTier)
        assertTrue(pocket.disableRealtimeBlur)
        assertFalse(pocket.enableFocusBounce)
        assertFalse(pocket.enableFocusShadow)
        assertTrue(pocket.preferRgb565)
        assertEquals(2, pocket.beyondBoundsItemCount)
        assertEquals(480, pocket.coverMaxDecodePx)

        val s905 = OmniPerformanceProfile.fromTier(DeviceTier.MID_S905_TV)
        assertTrue(s905.isLowPowerTier)
        assertTrue(s905.disableRealtimeBlur)
        assertFalse(s905.enableFocusBounce)
        assertEquals(420, s905.coverMaxDecodePx)

        val legacy = OmniPerformanceProfile.fromTier(DeviceTier.LEGACY_LOW_RAM)
        assertTrue(legacy.isLowPowerTier)
        assertFalse(legacy.enableAmbientBackdrop)
        assertEquals(1, legacy.beyondBoundsItemCount)
        assertEquals(320, legacy.coverMaxDecodePx)

        val flagship = OmniPerformanceProfile.fromTier(DeviceTier.FLAGSHIP_TV)
        assertFalse(flagship.isLowPowerTier)
        assertFalse(flagship.disableRealtimeBlur)
        assertTrue(flagship.enableFocusBounce)
        assertTrue(flagship.enableFocusShadow)
        assertFalse(flagship.preferRgb565)
        assertEquals(4, flagship.beyondBoundsItemCount)
        assertEquals(720, flagship.coverMaxDecodePx)

        val flagshipLite = OmniPerformanceProfile.fromTier(DeviceTier.FLAGSHIP_TV, liteMode = true)
        assertTrue(flagshipLite.isLowPowerTier)
        assertTrue(flagshipLite.disableRealtimeBlur)
        assertFalse(flagshipLite.enableAmbientBackdrop)
        assertEquals(1, flagshipLite.beyondBoundsItemCount)
    }
}
