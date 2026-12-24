package blbl.cat3399.omni

import blbl.cat3399.aerial.ui.LocaleHelper

/**
 * Localizes [OmniChannel.name] purely in Kotlin without ever modifying [OmniChannel.id].
 *
 * Go Core (`libmydouyin_core.so`) currently returns hardcoded Simplified Chinese channel
 * titles for YouTube (`首页`, `订阅`, `音乐`, `新闻`, `课程`, `体育`, `直播`), so this
 * helper ensures top toolbar tabs follow the active app language (`zh-HK`, `zh-TW`, `zh-CN`, `en`).
 */
internal object OmniChannelLocalizer {

    private data class LocalizedLabel(
        val zhHant: String,
        val zhHans: String,
        val en: String,
    )

    private val BY_ID: Map<String, LocalizedLabel> = mapOf(
        "home" to LocalizedLabel("首頁", "首页", "Home"),
        "subs" to LocalizedLabel("訂閱", "订阅", "Subscriptions"),
        "subscriptions" to LocalizedLabel("訂閱", "订阅", "Subscriptions"),
        "music" to LocalizedLabel("音樂", "音乐", "Music"),
        "news" to LocalizedLabel("新聞", "新闻", "News"),
        "courses" to LocalizedLabel("課程", "课程", "Courses"),
        "sports" to LocalizedLabel("體育", "体育", "Sports"),
        "live" to LocalizedLabel("直播", "直播", "Live"),
        "gaming" to LocalizedLabel("遊戲", "游戏", "Gaming"),
        "movies" to LocalizedLabel("電影", "电影", "Movies"),
        "trending" to LocalizedLabel("趨勢", "趋势", "Trending"),
        "hot" to LocalizedLabel("熱門", "热门", "Popular"),
        "popular" to LocalizedLabel("熱門", "热门", "Popular"),
        "entertainment" to LocalizedLabel("娛樂", "娱乐", "Entertainment"),
        "fashion" to LocalizedLabel("時尚", "时尚", "Fashion"),
        "travel" to LocalizedLabel("旅遊", "旅游", "Travel"),
        "knowledge" to LocalizedLabel("知識", "知识", "Knowledge"),
        "history" to LocalizedLabel("歷史", "历史", "History"),
        "following" to LocalizedLabel("關注", "关注", "Following"),
        "recommend" to LocalizedLabel("推薦", "推荐", "Recommended"),
        "featured" to LocalizedLabel("精選", "精选", "Featured"),
        "all" to LocalizedLabel("全部", "全部", "All"),
        "anime" to LocalizedLabel("動漫", "动漫", "Anime"),
        "animation" to LocalizedLabel("動畫", "动画", "Animation"),
        "library" to LocalizedLabel("媒體庫", "媒体库", "Library"),
        "track" to LocalizedLabel("追劇", "追剧", "Following"),
    )

    private val BY_SIMPLIFIED_TITLE: Map<String, LocalizedLabel> = mapOf(
        "首页" to LocalizedLabel("首頁", "首页", "Home"),
        "订阅" to LocalizedLabel("訂閱", "订阅", "Subscriptions"),
        "音乐" to LocalizedLabel("音樂", "音乐", "Music"),
        "新闻" to LocalizedLabel("新聞", "新闻", "News"),
        "课程" to LocalizedLabel("課程", "课程", "Courses"),
        "体育" to LocalizedLabel("體育", "体育", "Sports"),
        "直播" to LocalizedLabel("直播", "直播", "Live"),
        "游戏" to LocalizedLabel("遊戲", "游戏", "Gaming"),
        "电影" to LocalizedLabel("電影", "电影", "Movies"),
        "热门" to LocalizedLabel("熱門", "热门", "Popular"),
        "趋势" to LocalizedLabel("趨勢", "趋势", "Trending"),
        "发烧" to LocalizedLabel("發燒", "发烧", "Trending"),
        "娱乐" to LocalizedLabel("娛樂", "娱乐", "Entertainment"),
        "时尚" to LocalizedLabel("時尚", "时尚", "Fashion"),
        "旅游" to LocalizedLabel("旅遊", "旅游", "Travel"),
        "知识" to LocalizedLabel("知識", "知识", "Knowledge"),
        "历史" to LocalizedLabel("歷史", "历史", "History"),
        "关注" to LocalizedLabel("關注", "关注", "Following"),
        "推荐" to LocalizedLabel("推薦", "推荐", "Recommended"),
        "精选" to LocalizedLabel("精選", "精选", "Featured"),
        "全部" to LocalizedLabel("全部", "全部", "All"),
        "动漫" to LocalizedLabel("動漫", "动漫", "Anime"),
        "动画" to LocalizedLabel("動畫", "动画", "Animation"),
        "媒体库" to LocalizedLabel("媒體庫", "媒体库", "Library"),
        "追剧" to LocalizedLabel("追劇", "追剧", "Following"),
        "推荐榜" to LocalizedLabel("推薦榜", "推荐榜", "Top Picks"),
        "热播榜" to LocalizedLabel("熱播榜", "热播榜", "Most Watched"),
        "新剧榜" to LocalizedLabel("新劇榜", "新剧榜", "New Releases"),
        "西饭短剧" to LocalizedLabel("西飯短劇", "西饭短剧", "XiFan"),
        "河马短剧" to LocalizedLabel("河馬短劇", "河马短剧", "HeMa"),
    )

    private val BY_TRADITIONAL_TITLE: Map<String, LocalizedLabel> =
        BY_SIMPLIFIED_TITLE.values.associateBy { it.zhHant }

    fun localize(channel: OmniChannel, languageTag: String): OmniChannel {
        val normLang = LocaleHelper.normalizeLanguageTag(languageTag)
        val trimmedName = channel.name.trim()
        val entry = BY_ID[channel.id.trim().lowercase()]
            ?: BY_SIMPLIFIED_TITLE[trimmedName]
            ?: BY_TRADITIONAL_TITLE[trimmedName]
            ?: return channel
        val resolved = when (normLang) {
            LocaleHelper.LANG_ZH_CN -> entry.zhHans
            LocaleHelper.LANG_EN -> entry.en
            else -> entry.zhHant
        }
        return if (resolved == channel.name) channel else channel.copy(name = resolved)
    }

    fun localizeAll(channels: List<OmniChannel>, languageTag: String): List<OmniChannel> =
        channels.map { localize(it, languageTag) }
}
