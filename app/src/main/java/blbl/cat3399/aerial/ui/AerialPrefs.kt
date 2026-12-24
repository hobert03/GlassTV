package blbl.cat3399.aerial.ui

import android.app.ActivityManager
import android.content.Context
import blbl.cat3399.aerial.audio.DolbyDecoderMode
import blbl.cat3399.aerial.audio.DolbyVisionPolicy
import blbl.cat3399.aerial.glass.GlassThemeMode
import blbl.cat3399.aerial.glass.GlassVisualStyle
import blbl.cat3399.core.device.AudioDecodeRecommendation
import blbl.cat3399.core.device.DeviceProfileEngine
import blbl.cat3399.core.device.RecommendedDeviceDefaults
import blbl.cat3399.core.net.BiliClient
import blbl.cat3399.player.hdr.HdrModePolicy
import blbl.cat3399.ui.theme.AccentColorStyle
import blbl.cat3399.ui.theme.BiliGlassThemeStyle
import blbl.cat3399.ui.theme.RenderEffectTier

enum class CoreMode {
    BILI_ONLY,
    OMNI_CORE,
}

enum class HdrPeakNitsMode { AUTO_EDID, MANUAL }

object AerialPrefs {
    private const val FILE = "aerial_bili_prefs"
    const val PREFS_FILE_NAME = FILE
    const val KEY_APP_LANGUAGE = "app_language"
    const val KEY_CORE_MODE = "core_mode"
    const val KEY_CORE_LOCKED = "core_locked"
    const val KEY_ENABLED_PLATFORMS = "enabled_platforms"
    const val KEY_LAST_PLATFORM = "last_active_platform"
    const val PLATFORM_BILIBILI = "bilibili"
    const val PLATFORM_YOUTUBE = "youtube"
    const val PLATFORM_DOUYIN = "douyin"
    const val PLATFORM_HONGGUO = "hongguo"
    val ALL_PLATFORMS = listOf(PLATFORM_BILIBILI, PLATFORM_YOUTUBE, PLATFORM_DOUYIN, PLATFORM_HONGGUO)
    private const val KEY_DOLBY_MODE = "dolby_decoder_mode"
    private const val KEY_DV_POLICY = "dolby_vision_policy"
    private const val KEY_VISUAL_STYLE = "visual_style"
    private const val KEY_THEME_MODE = "theme_mode"
    private const val KEY_BILIGLASS_THEME_STYLE = "biliglass_theme_style"
    private const val KEY_ACCENT_COLOR_STYLE = "accent_color_style"
    private const val KEY_AMBIENT_BACKDROP = "ambient_backdrop"
    private const val KEY_WSOLA_SPEED = "wsola_speed_enabled"
    private const val KEY_HDMI_PASSTHROUGH = "hdmi_passthrough"
    private const val KEY_UPMIX_MODE = "upmix_mode"
    private const val KEY_GLASS_FORCE_UNLOCK = "glass_force_unlock"
    private const val KEY_SDR_TO_HDR = "sdrToHdrEnabled"
    private const val KEY_HDR_PEAK_MODE = "hdrPeakNitsMode"
    private const val KEY_HDR_MANUAL_NITS = "hdrManualPeakNits"
    private const val KEY_FRAME_INTERP = "frameInterpolationEnabled"
    private const val KEY_AUTO_PLAY_NEXT = "auto_play_next"
    private const val KEY_SINGLE_LOOP = "single_loop_enabled"
    private const val KEY_MATCH_FRAME_RATE = "match_frame_rate"
    private const val KEY_SMART_CODEC = "smart_codec_mode"
    private const val KEY_DM_OPACITY = "dm_opacity"
    private const val KEY_DM_FONT_SP = "dm_font_sp"
    private const val KEY_DM_AREA = "dm_area"
    private const val KEY_FIRST_RUN_PROFILE_APPLIED = "first_run_device_profile_applied"
    private const val KEY_LAST_UPDATE_CHECK_AT_MS = "last_update_check_at_ms"
    private const val KEY_LITE_PERFORMANCE_MODE = "lite_performance_mode"
    const val UPDATE_CHECK_INTERVAL_MS = 7L * 24L * 60L * 60L * 1000L

    private fun sp(context: Context) =
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    /**
     * Persisted UI & core language tag ("zh-HK", "zh-TW", "zh-CN", "en").
     * Defaults to "zh-HK" (Traditional Chinese - Hong Kong) on fresh installs.
     */
    fun getAppLanguage(context: Context): String =
        LocaleHelper.normalizeLanguageTag(sp(context).getString(KEY_APP_LANGUAGE, LocaleHelper.DEFAULT_LANGUAGE))

    fun setAppLanguage(context: Context, languageTag: String) {
        val normalized = LocaleHelper.normalizeLanguageTag(languageTag)
        // Synchronous commit so an immediate Activity.recreate() reads the updated tag.
        sp(context).edit().putString(KEY_APP_LANGUAGE, normalized).commit()
    }

    @Synchronized
    fun getLockedCoreMode(context: Context): CoreMode? {
        val prefs = sp(context)
        if (!prefs.getBoolean(KEY_CORE_LOCKED, false)) return null
        val raw = prefs.getString(KEY_CORE_MODE, null) ?: return null
        return runCatching { CoreMode.valueOf(raw) }.getOrNull()
    }

    @Synchronized
    fun lockCoreModeOnce(context: Context, mode: CoreMode): Boolean {
        val prefs = sp(context)
        if (prefs.getBoolean(KEY_CORE_LOCKED, false)) return false
        val defaultPlatforms = when (mode) {
            CoreMode.BILI_ONLY -> setOf(PLATFORM_BILIBILI)
            CoreMode.OMNI_CORE -> ALL_PLATFORMS.toSet()
        }
        return prefs.edit()
            .putString(KEY_CORE_MODE, mode.name)
            .putBoolean(KEY_CORE_LOCKED, true)
            .putStringSet(KEY_ENABLED_PLATFORMS, defaultPlatforms)
            .commit()
    }

    fun normalizePlatformId(raw: String): String = when (raw.trim().lowercase()) {
        "bili", "bilibili" -> PLATFORM_BILIBILI
        "youtube", "yt" -> PLATFORM_YOUTUBE
        "douyin", "dy" -> PLATFORM_DOUYIN
        "hongguo", "hg" -> PLATFORM_HONGGUO
        else -> raw.trim().lowercase()
    }

    @Synchronized
    fun getEnabledPlatforms(context: Context): Set<String> {
        val prefs = sp(context)
        val stored = prefs.getStringSet(KEY_ENABLED_PLATFORMS, null)
        if (stored != null && stored.isNotEmpty()) {
            val filtered = ALL_PLATFORMS.filter { id ->
                stored.any { normalizePlatformId(it) == id }
            }.toCollection(LinkedHashSet())
            if (filtered.isNotEmpty()) return filtered
        }
        // Auto-migrate legacy single-mode lock
        val migrated = when (getLockedCoreMode(context)) {
            CoreMode.BILI_ONLY -> linkedSetOf(PLATFORM_BILIBILI)
            CoreMode.OMNI_CORE, null -> ALL_PLATFORMS.toCollection(LinkedHashSet())
        }
        prefs.edit().putStringSet(KEY_ENABLED_PLATFORMS, migrated).apply()
        return migrated
    }

    @Synchronized
    fun setEnabledPlatforms(context: Context, platforms: Set<String>): Set<String> {
        val normalized = ALL_PLATFORMS.filter { id ->
            platforms.any { normalizePlatformId(it) == id }
        }.toCollection(LinkedHashSet())
        val safe = if (normalized.isEmpty()) linkedSetOf(PLATFORM_BILIBILI) else normalized
        sp(context).edit().putStringSet(KEY_ENABLED_PLATFORMS, safe).commit()
        return safe
    }

    fun isPlatformEnabled(context: Context, platformId: String): Boolean {
        val norm = normalizePlatformId(platformId)
        return norm in getEnabledPlatforms(context)
    }

    fun isYouTubeEnabled(context: Context): Boolean =
        isPlatformEnabled(context, PLATFORM_YOUTUBE)

    fun getLastActivePlatform(context: Context): String {
        val raw = sp(context).getString(KEY_LAST_PLATFORM, "").orEmpty()
        return normalizePlatformId(raw).ifBlank { PLATFORM_BILIBILI }
    }

    fun setLastActivePlatform(context: Context, platformId: String) {
        val norm = normalizePlatformId(platformId)
        if (norm in ALL_PLATFORMS) {
            sp(context).edit().putString(KEY_LAST_PLATFORM, norm).apply()
        }
    }

    fun getDolbyDecoderMode(context: Context): DolbyDecoderMode =
        DolbyDecoderMode.fromPref(sp(context).getString(KEY_DOLBY_MODE, DolbyDecoderMode.PREFER_FFMPEG.prefValue))

    fun setDolbyDecoderMode(context: Context, mode: DolbyDecoderMode) {
        sp(context).edit().putString(KEY_DOLBY_MODE, mode.prefValue).apply()
    }

    fun getDolbyVisionPolicy(context: Context): DolbyVisionPolicy =
        DolbyVisionPolicy.fromPref(sp(context).getString(KEY_DV_POLICY, DolbyVisionPolicy.AUTO.prefValue))

    fun setDolbyVisionPolicy(context: Context, policy: DolbyVisionPolicy) {
        sp(context).edit().putString(KEY_DV_POLICY, policy.prefValue).apply()
    }

    fun getVisualStyle(context: Context): GlassVisualStyle =
        GlassVisualStyle.fromPref(sp(context).getString(KEY_VISUAL_STYLE, GlassVisualStyle.LIQUID_GLASS.prefValue))

    fun setVisualStyle(context: Context, style: GlassVisualStyle) {
        sp(context).edit().putString(KEY_VISUAL_STYLE, style.prefValue).apply()
    }

    fun getThemeMode(context: Context): GlassThemeMode =
        GlassThemeMode.fromPref(sp(context).getString(KEY_THEME_MODE, GlassThemeMode.LIGHT.prefValue))

    fun setThemeMode(context: Context, mode: GlassThemeMode) {
        sp(context).edit().putString(KEY_THEME_MODE, mode.prefValue).apply()
    }

    /**
     * 4 selectable themes: LIQUID_LIGHT, LIQUID_DARK, GAPPS_LIGHT, GAPPS_DARK.
     * Smoothly migrates legacy `gm3_expressive` / `m3_tonal` values to GAPPS_LIGHT.
     */
    fun getBiliGlassThemeStyle(context: Context): BiliGlassThemeStyle {
        val raw = sp(context).getString(KEY_BILIGLASS_THEME_STYLE, null)
        if (!raw.isNullOrBlank()) {
            val resolved = BiliGlassThemeStyle.fromPref(raw)
            if (resolved.prefValue != raw) {
                sp(context).edit().putString(KEY_BILIGLASS_THEME_STYLE, resolved.prefValue).apply()
            }
            return lockGlass(context, resolved)
        }
        return lockGlass(
            context,
            when {
                getVisualStyle(context) == GlassVisualStyle.M3_TONAL ->
                    if (getThemeMode(context) == GlassThemeMode.DARK) BiliGlassThemeStyle.GAPPS_DARK else BiliGlassThemeStyle.GAPPS_LIGHT
                getThemeMode(context) == GlassThemeMode.DARK -> BiliGlassThemeStyle.LIQUID_DARK
                else -> BiliGlassThemeStyle.LIQUID_LIGHT
            },
        )
    }

    /** Non-whitelisted SoCs keep liquid glass locked: it maps to the same-brightness GApps-like theme. */
    private fun lockGlass(context: Context, style: BiliGlassThemeStyle): BiliGlassThemeStyle = when {
        style.isGapps || isGlassAllowed(context) -> style
        style == BiliGlassThemeStyle.LIQUID_DARK -> BiliGlassThemeStyle.GAPPS_DARK
        else -> BiliGlassThemeStyle.GAPPS_LIGHT
    }

    fun setBiliGlassThemeStyle(context: Context, requested: BiliGlassThemeStyle) {
        val style = lockGlass(context, requested)
        val (vis, mode) = when (style) {
            BiliGlassThemeStyle.LIQUID_LIGHT -> GlassVisualStyle.LIQUID_GLASS to GlassThemeMode.LIGHT
            BiliGlassThemeStyle.LIQUID_DARK -> GlassVisualStyle.LIQUID_GLASS to GlassThemeMode.DARK
            BiliGlassThemeStyle.GAPPS_LIGHT -> GlassVisualStyle.M3_TONAL to GlassThemeMode.LIGHT
            BiliGlassThemeStyle.GAPPS_DARK -> GlassVisualStyle.M3_TONAL to GlassThemeMode.DARK
        }
        sp(context).edit()
            .putString(KEY_BILIGLASS_THEME_STYLE, style.prefValue)
            .putString(KEY_VISUAL_STYLE, vis.prefValue)
            .putString(KEY_THEME_MODE, mode.prefValue)
            .putBoolean(KEY_AMBIENT_BACKDROP, !style.isGapps)
            .apply()
    }

    fun getAccentColorStyle(context: Context): AccentColorStyle =
        AccentColorStyle.fromPref(sp(context).getString(KEY_ACCENT_COLOR_STYLE, AccentColorStyle.DEFAULT.prefValue))

    fun setAccentColorStyle(context: Context, style: AccentColorStyle) {
        sp(context).edit().putString(KEY_ACCENT_COLOR_STYLE, style.prefValue).apply()
    }

    fun isAmbientBackdropEnabled(context: Context): Boolean =
        sp(context).getBoolean(KEY_AMBIENT_BACKDROP, true)

    fun setAmbientBackdropEnabled(context: Context, enabled: Boolean) {
        sp(context).edit().putBoolean(KEY_AMBIENT_BACKDROP, enabled).apply()
    }

    fun isSdrToHdrEnabled(context: Context): Boolean = sp(context).getBoolean(KEY_SDR_TO_HDR, false)

    fun setSdrToHdrEnabled(context: Context, enabled: Boolean) {
        sp(context).edit().putBoolean(KEY_SDR_TO_HDR, enabled).apply()
    }

    fun getHdrPeakNitsMode(context: Context): HdrPeakNitsMode =
        if (sp(context).getString(KEY_HDR_PEAK_MODE, null) == HdrPeakNitsMode.MANUAL.name) HdrPeakNitsMode.MANUAL else HdrPeakNitsMode.AUTO_EDID

    fun setHdrPeakNitsMode(context: Context, mode: HdrPeakNitsMode) {
        sp(context).edit().putString(KEY_HDR_PEAK_MODE, mode.name).apply()
    }

    /** Manual peak luminance in nits, clamped to 100..4000 (default 600). */
    fun getHdrManualPeakNits(context: Context): Int = sp(context).getInt(KEY_HDR_MANUAL_NITS, 600).coerceIn(100, 4000)

    fun setHdrManualPeakNits(context: Context, nits: Int) {
        sp(context).edit().putInt(KEY_HDR_MANUAL_NITS, nits.coerceIn(100, 4000)).apply()
    }

    fun isFrameInterpolationEnabled(context: Context): Boolean = sp(context).getBoolean(KEY_FRAME_INTERP, false)

    fun setFrameInterpolationEnabled(context: Context, enabled: Boolean) {
        sp(context).edit().putBoolean(KEY_FRAME_INTERP, enabled).apply()
    }

    fun isHdmiPassthroughEnabled(context: Context): Boolean = sp(context).getBoolean(KEY_HDMI_PASSTHROUGH, false)

    fun setHdmiPassthroughEnabled(context: Context, enabled: Boolean) {
        sp(context).edit().putBoolean(KEY_HDMI_PASSTHROUGH, enabled).apply()
    }

    /** 0 = off, 6 = 5.1, 8 = 7.1. */
    fun getUpmixMode(context: Context): Int = sp(context).getInt(KEY_UPMIX_MODE, 0).let { if (it == 6 || it == 8) it else 0 }

    fun setUpmixMode(context: Context, mode: Int) {
        sp(context).edit().putInt(KEY_UPMIX_MODE, mode).apply()
    }

    fun isGlassForceUnlocked(context: Context): Boolean = sp(context).getBoolean(KEY_GLASS_FORCE_UNLOCK, false)

    fun setGlassForceUnlocked(context: Context, enabled: Boolean) {
        sp(context).edit().putBoolean(KEY_GLASS_FORCE_UNLOCK, enabled).apply()
    }

    /** Liquid glass is open on whitelisted SoCs, or anywhere once the advanced force-unlock is on. */
    fun isGlassAllowed(context: Context): Boolean =
        isGlassForceUnlocked(context) || DeviceProfileEngine.isGlassWhitelisted(DeviceProfileEngine.getSnapshot(context).tier)

    fun isWsolaEnabled(context: Context): Boolean =
        sp(context).getBoolean(KEY_WSOLA_SPEED, true)

    fun setWsolaEnabled(context: Context, enabled: Boolean) {
        sp(context).edit().putBoolean(KEY_WSOLA_SPEED, enabled).apply()
    }

    fun isAutoPlayNextEnabled(context: Context): Boolean =
        sp(context).getBoolean(KEY_AUTO_PLAY_NEXT, true)

    fun setAutoPlayNextEnabled(context: Context, enabled: Boolean) {
        sp(context).edit().putBoolean(KEY_AUTO_PLAY_NEXT, enabled).apply()
    }

    fun isSingleLoopEnabled(context: Context): Boolean =
        sp(context).getBoolean(KEY_SINGLE_LOOP, false)

    fun setSingleLoopEnabled(context: Context, enabled: Boolean) {
        sp(context).edit().putBoolean(KEY_SINGLE_LOOP, enabled).apply()
    }

    fun getLastUpdateCheckAtMs(context: Context): Long =
        sp(context).getLong(KEY_LAST_UPDATE_CHECK_AT_MS, 0L)

    fun setLastUpdateCheckAtMs(context: Context, timestampMs: Long) {
        sp(context).edit().putLong(KEY_LAST_UPDATE_CHECK_AT_MS, timestampMs).apply()
    }

    /**
     * Lite performance mode for low-RAM TV boxes:
     * defaults to system [ActivityManager.isLowRamDevice] until explicitly toggled.
     */
    fun isLitePerformanceMode(context: Context): Boolean {
        val prefs = sp(context)
        if (prefs.contains(KEY_LITE_PERFORMANCE_MODE)) {
            return prefs.getBoolean(KEY_LITE_PERFORMANCE_MODE, false)
        }
        val am = context.applicationContext.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        return am?.isLowRamDevice == true
    }

    fun setLitePerformanceMode(context: Context, enabled: Boolean) {
        sp(context).edit().putBoolean(KEY_LITE_PERFORMANCE_MODE, enabled).apply()
    }

    fun isMatchFrameRateEnabled(context: Context): Boolean =
        sp(context).getBoolean(KEY_MATCH_FRAME_RATE, false)

    fun setMatchFrameRateEnabled(context: Context, enabled: Boolean) {
        sp(context).edit().putBoolean(KEY_MATCH_FRAME_RATE, enabled).apply()
    }

    /** "AUTO" (chip-aware), "HEVC", "AV1", or "AVC". */
    fun getPreferredCodecMode(context: Context): String =
        sp(context).getString(KEY_SMART_CODEC, "AUTO") ?: "AUTO"

    fun setPreferredCodecMode(context: Context, mode: String) {
        sp(context).edit().putString(KEY_SMART_CODEC, mode).apply()
        if (mode != "AUTO") setPreferredCodec(mode)
    }

    fun getDanmakuOpacity(context: Context): Float =
        sp(context).getFloat(KEY_DM_OPACITY, 0.85f).coerceIn(0.25f, 1.0f)

    fun setDanmakuOpacity(context: Context, opacity: Float) {
        sp(context).edit().putFloat(KEY_DM_OPACITY, opacity.coerceIn(0.25f, 1.0f)).apply()
    }

    fun getDanmakuFontSizeSp(context: Context): Float =
        sp(context).getFloat(KEY_DM_FONT_SP, 18f).coerceIn(14f, 26f)

    fun setDanmakuFontSizeSp(context: Context, spVal: Float) {
        sp(context).edit().putFloat(KEY_DM_FONT_SP, spVal.coerceIn(14f, 26f)).apply()
    }

    fun getDanmakuArea(context: Context): Float =
        sp(context).getFloat(KEY_DM_AREA, 0.65f).coerceIn(0.25f, 1.0f)

    fun setDanmakuArea(context: Context, area: Float) {
        sp(context).edit().putFloat(KEY_DM_AREA, area.coerceIn(0.25f, 1.0f)).apply()
    }

    fun preferredAudioId(): Int = BiliClient.prefs.playerPreferredAudioId
    fun setPreferredAudioId(id: Int) {
        BiliClient.prefs.playerPreferredAudioId = id
    }

    fun preferredQn(): Int = BiliClient.prefs.playerPreferredQn
    fun setPreferredQn(qn: Int) {
        BiliClient.prefs.playerPreferredQn = qn
    }

    fun preferredCodec(): String = BiliClient.prefs.playerPreferredCodec
    fun setPreferredCodec(codec: String) {
        BiliClient.prefs.playerPreferredCodec = codec
    }

    fun danmakuEnabled(): Boolean = BiliClient.prefs.danmakuEnabled
    fun setDanmakuEnabled(enabled: Boolean) {
        BiliClient.prefs.danmakuEnabled = enabled
    }

    /**
     * Applies [DeviceProfileEngine] recommended defaults once on first launch.
     * Never overwrites settings that the user has already customized.
     */
    fun applyFirstRunDeviceDefaultsIfNeeded(context: Context): Boolean {
        val prefs = sp(context)
        if (prefs.getBoolean(KEY_FIRST_RUN_PROFILE_APPLIED, false)) return false
        val snap = DeviceProfileEngine.getSnapshot(context)
        writeRecommendedDefaults(context, snap.recommended, markOnlyMissing = true)
        prefs.edit().putBoolean(KEY_FIRST_RUN_PROFILE_APPLIED, true).apply()
        return true
    }

    /**
     * One-click "Restore Recommended Settings" for the detected hardware tier.
     */
    fun restoreDeviceRecommendedDefaults(context: Context): RecommendedDeviceDefaults {
        val snap = DeviceProfileEngine.getSnapshot(context)
        val rec = DeviceProfileEngine.recommendedDefaults(snap.tier)
        writeRecommendedDefaults(context, rec, markOnlyMissing = false)
        sp(context).edit().putBoolean(KEY_FIRST_RUN_PROFILE_APPLIED, true).apply()
        return rec
    }

    private fun writeRecommendedDefaults(
        context: Context,
        rec: RecommendedDeviceDefaults,
        markOnlyMissing: Boolean,
    ) {
        val prefs = sp(context)
        val editor = prefs.edit()
        val style = if (rec.renderEffectTier == RenderEffectTier.PRESET_ANIM || !DeviceProfileEngine.isGlassWhitelisted(rec.tier)) {
            GlassVisualStyle.M3_TONAL
        } else {
            GlassVisualStyle.LIQUID_GLASS
        }
        val theme = if (rec.preferDarkTheme) GlassThemeMode.DARK else GlassThemeMode.LIGHT
        val dvPol = when (rec.hdrPolicy) {
            HdrModePolicy.AUTO -> DolbyVisionPolicy.AUTO
            HdrModePolicy.FORCE_OFF -> DolbyVisionPolicy.OFF
            HdrModePolicy.FORCE_ON -> DolbyVisionPolicy.FORCE_ON
        }
        val audioMode = when (rec.audioDecode) {
            AudioDecodeRecommendation.AUTO -> DolbyDecoderMode.AUTO_MS12_FFMPEG
            AudioDecodeRecommendation.FFMPEG_SW -> DolbyDecoderMode.PREFER_FFMPEG
        }
        if (!markOnlyMissing || !prefs.contains(KEY_VISUAL_STYLE)) {
            editor.putString(KEY_VISUAL_STYLE, style.prefValue)
        }
        if (!markOnlyMissing || !prefs.contains(KEY_THEME_MODE)) {
            editor.putString(KEY_THEME_MODE, theme.prefValue)
        }
        if (!markOnlyMissing || !prefs.contains(KEY_AMBIENT_BACKDROP)) {
            editor.putBoolean(KEY_AMBIENT_BACKDROP, style == GlassVisualStyle.LIQUID_GLASS)
        }
        if (!markOnlyMissing || !prefs.contains(KEY_DV_POLICY)) {
            editor.putString(KEY_DV_POLICY, dvPol.prefValue)
        }
        if (!markOnlyMissing || !prefs.contains(KEY_DOLBY_MODE)) {
            editor.putString(KEY_DOLBY_MODE, audioMode.prefValue)
        }
        editor.apply()
    }
}
