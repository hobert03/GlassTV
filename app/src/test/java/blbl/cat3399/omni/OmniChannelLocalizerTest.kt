package blbl.cat3399.omni

import org.junit.Assert.assertEquals
import org.junit.Test

class OmniChannelLocalizerTest {

    private val ytChannels = listOf(
        OmniChannel(id = "home", name = "首页"),
        OmniChannel(id = "subs", name = "订阅"),
        OmniChannel(id = "music", name = "音乐"),
        OmniChannel(id = "news", name = "新闻"),
        OmniChannel(id = "courses", name = "课程"),
        OmniChannel(id = "sports", name = "体育"),
        OmniChannel(id = "live", name = "直播"),
    )

    @Test
    fun localizesYouTubeChannelsToTraditionalChineseAndPreservesIds() {
        val hk = OmniChannelLocalizer.localizeAll(ytChannels, "zh-HK")
        assertEquals(
            listOf("首頁", "訂閱", "音樂", "新聞", "課程", "體育", "直播"),
            hk.map { it.name },
        )
        assertEquals(ytChannels.map { it.id }, hk.map { it.id })

        val tw = OmniChannelLocalizer.localizeAll(ytChannels, "zh-TW")
        assertEquals(hk, tw)
    }

    @Test
    fun localizesYouTubeChannelsToSimplifiedAndEnglish() {
        val cn = OmniChannelLocalizer.localizeAll(ytChannels, "zh-CN")
        assertEquals(
            listOf("首页", "订阅", "音乐", "新闻", "课程", "体育", "直播"),
            cn.map { it.name },
        )
        assertEquals(ytChannels.map { it.id }, cn.map { it.id })

        val en = OmniChannelLocalizer.localizeAll(ytChannels, "en")
        assertEquals(
            listOf("Home", "Subscriptions", "Music", "News", "Courses", "Sports", "Live"),
            en.map { it.name },
        )
        assertEquals(ytChannels.map { it.id }, en.map { it.id })
    }

    @Test
    fun fallsBackToTitleMappingForExtendedLabels() {
        val raw = listOf(
            OmniChannel(id = "c1", name = "游戏"),
            OmniChannel(id = "c2", name = "电影"),
            OmniChannel(id = "c3", name = "热门"),
            OmniChannel(id = "c4", name = "趋势"),
            OmniChannel(id = "c5", name = "动漫"),
            OmniChannel(id = "c6", name = "未知自訂"),
        )
        val localized = OmniChannelLocalizer.localizeAll(raw, "zh-HK")
        assertEquals(
            listOf("遊戲", "電影", "熱門", "趨勢", "動漫", "未知自訂"),
            localized.map { it.name },
        )
        assertEquals(raw.map { it.id }, localized.map { it.id })
    }
}
