package blbl.cat3399.aerial.subtitle

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SubtitleEngineTest {

    @Test
    fun parseBiliJson_sortsAndFilters() {
        val raw = """
            {
              "body": [
                {"from": 3.0, "to": 5.0, "content": "第二句"},
                {"from": 0.5, "to": 2.0, "content": "第一句"},
                {"from": 6.0, "to": 6.0, "content": "無效區間"}
              ]
            }
        """.trimIndent()
        val cues = SubtitleEngine.parseBiliJson(raw)
        assertEquals(2, cues.size)
        assertEquals(500L, cues[0].startMs)
        assertEquals(2000L, cues[0].endMs)
        assertEquals("第一句", cues[0].text)
        assertEquals(3000L, cues[1].startMs)
        assertEquals("第二句", cues[1].text)
    }

    @Test
    fun parseYouTubeJson3_joinsSegsAndHandlesDuration() {
        val raw = """
            {
              "events": [
                {"tStartMs": 1200, "dDurationMs": 2300, "segs": [{"utf8": "Hello "}, {"utf8": "World"}]},
                {"tStartMs": 5000, "segs": [{"utf8": "Fallback"}]}
              ]
            }
        """.trimIndent()
        val cues = SubtitleEngine.parseYouTubeJson3(raw)
        assertEquals(2, cues.size)
        assertEquals("Hello World", cues[0].text)
        assertEquals(3500L, cues[0].endMs)
        assertEquals("Fallback", cues[1].text)
        assertEquals(8000L, cues[1].endMs)
    }

    @Test
    fun parseWebVtt_parsesTimestampsAndStripsTags() {
        val raw = """
            WEBVTT

            00:00:01.200 --> 00:00:03.500 align:center
            <i>你好</i>
            世界

            01:02.000 --> 01:04.500
            Test line
        """.trimIndent()
        val cues = SubtitleEngine.parseWebVtt(raw)
        assertEquals(2, cues.size)
        assertEquals(1200L, cues[0].startMs)
        assertEquals(3500L, cues[0].endMs)
        assertEquals("你好\n世界", cues[0].text)
        assertEquals(62_000L, cues[1].startMs)
        assertEquals("Test line", cues[1].text)
    }

    @Test
    fun sortTracksForLocale_prioritizesManualCcOverAi() {
        val raw = listOf(
            SubtitleTrackOption(
                id = "ai",
                label = "中文（自動生成） [AI]",
                languageCode = "zh",
                url = "https://aisubtitle.hdslb.com/ai.json",
                format = "bili_json",
                isAiGenerated = true,
            ),
            SubtitleTrackOption(
                id = "manual_hk",
                label = "繁體中文（香港）",
                languageCode = "zh-HK",
                url = "https://aisubtitle.hdslb.com/hk.json",
                format = "bili_json",
                isAiGenerated = false,
            ),
            SubtitleTrackOption(
                id = "manual_en",
                label = "English",
                languageCode = "en",
                url = "https://aisubtitle.hdslb.com/en.json",
                format = "bili_json",
                isAiGenerated = false,
            ),
        )
        val sorted = SubtitleEngine.sortTracksForLocale(raw, "zh-HK")
        assertEquals(3, sorted.size)
        assertEquals("manual_hk", sorted[0].id)
        assertTrue(!sorted[0].isAiGenerated)
        assertEquals("ai", sorted[1].id)
        assertTrue(sorted[1].isAiGenerated)
        assertEquals("manual_en", sorted[2].id)
    }

    @Test
    fun findActiveCueText_binarySearchMatchesBoundaries() {
        val cues = listOf(
            SubtitleCue(1000L, 2000L, "A"),
            SubtitleCue(2500L, 4000L, "B"),
            SubtitleCue(4000L, 6000L, "C"),
        )
        assertNull(SubtitleEngine.findActiveCueText(cues, 500L))
        assertEquals("A", SubtitleEngine.findActiveCueText(cues, 1000L))
        assertEquals("A", SubtitleEngine.findActiveCueText(cues, 1500L))
        assertEquals("A", SubtitleEngine.findActiveCueText(cues, 2000L))
        assertNull(SubtitleEngine.findActiveCueText(cues, 2200L))
        assertEquals("B", SubtitleEngine.findActiveCueText(cues, 2500L))
        assertEquals("C", SubtitleEngine.findActiveCueText(cues, 4000L))
        assertEquals("C", SubtitleEngine.findActiveCueText(cues, 6000L))
        assertNull(SubtitleEngine.findActiveCueText(cues, 6001L))
    }
}
