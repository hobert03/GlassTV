package blbl.cat3399.aerial.subtitle

import blbl.cat3399.omni.OmniSubtitleTrack
import org.json.JSONArray
import org.json.JSONObject

data class SubtitleCue(
    val startMs: Long,
    val endMs: Long,
    val text: String,
)

enum class SubtitleSourceKind {
    BILI,
    YOUTUBE,
}

enum class SubtitleFontSize(val label: String, val sp: Float) {
    SMALL("小", 17f),
    MEDIUM("中", 21f),
    LARGE("大", 26f),
}

data class SubtitleTrackOption(
    val id: String,
    val label: String,
    val languageCode: String,
    val url: String,
    val format: String = "json", // "bili_json" | "json3" | "vtt"
    val isAiGenerated: Boolean = false,
    val isTranslated: Boolean = false,
    val sourceKind: SubtitleSourceKind = SubtitleSourceKind.BILI,
)

object SubtitleEngine {

    /**
     * Parses Bilibili subtitle JSON (`{"body":[{"from":0.5,"to":2.1,"content":"..."}]}`)
     * into a list of [SubtitleCue] sorted by `startMs`.
     */
    @Suppress("UNCHECKED_CAST")
    fun parseBiliJson(rawJson: String): List<SubtitleCue> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val root = MiniJson.parse(rawJson) as? Map<String, Any?> ?: return@runCatching emptyList()
            val body = root["body"] as? List<Any?> ?: return@runCatching emptyList()
            buildList(body.size) {
                for (entry in body) {
                    val obj = entry as? Map<String, Any?> ?: continue
                    val fromSec = (obj["from"] as? Number)?.toDouble() ?: -1.0
                    val toSec = (obj["to"] as? Number)?.toDouble() ?: -1.0
                    val text = (obj["content"] as? String).orEmpty().trim()
                    if (fromSec >= 0.0 && toSec > fromSec && text.isNotEmpty()) {
                        add(
                            SubtitleCue(
                                startMs = (fromSec * 1000.0).toLong(),
                                endMs = (toSec * 1000.0).toLong(),
                                text = text,
                            ),
                        )
                    }
                }
            }.sortedBy { it.startMs }
        }.getOrDefault(emptyList())
    }

    /**
     * Parses YouTube `fmt=json3` subtitle payload (`{"events":[{"tStartMs":1000,"dDurationMs":2000,"segs":[{"utf8":"..."}]}]}`).
     */
    @Suppress("UNCHECKED_CAST")
    fun parseYouTubeJson3(rawJson: String): List<SubtitleCue> {
        if (rawJson.isBlank()) return emptyList()
        return runCatching {
            val root = MiniJson.parse(rawJson) as? Map<String, Any?> ?: return@runCatching emptyList()
            val events = root["events"] as? List<Any?> ?: return@runCatching emptyList()
            buildList(events.size) {
                for (entry in events) {
                    val ev = entry as? Map<String, Any?> ?: continue
                    val startMs = (ev["tStartMs"] as? Number)?.toLong() ?: -1L
                    if (startMs < 0L) continue
                    val durationMs = (ev["dDurationMs"] as? Number)?.toLong() ?: 0L
                    val segs = ev["segs"] as? List<Any?> ?: continue
                    val sb = StringBuilder()
                    for (segEntry in segs) {
                        val seg = segEntry as? Map<String, Any?> ?: continue
                        val utf8 = (seg["utf8"] as? String).orEmpty()
                        if (utf8.isNotEmpty()) sb.append(utf8)
                    }
                    val text = sb.toString().replace("\r", "").trim()
                    if (text.isNotEmpty()) {
                        val endMs = if (durationMs > 0L) startMs + durationMs else startMs + 3000L
                        add(SubtitleCue(startMs = startMs, endMs = endMs, text = text))
                    }
                }
            }.sortedBy { it.startMs }
        }.getOrDefault(emptyList())
    }

    /**
     * Parses WebVTT subtitles into sorted [SubtitleCue] entries.
     */
    fun parseWebVtt(rawVtt: String): List<SubtitleCue> {
        if (rawVtt.isBlank()) return emptyList()
        val lines = rawVtt.replace("\r\n", "\n").replace("\r", "\n").split("\n")
        val cues = mutableListOf<SubtitleCue>()
        var i = 0
        while (i < lines.size) {
            val line = lines[i].trim()
            if (line.contains("-->")) {
                val parts = line.split("-->")
                if (parts.size >= 2) {
                    val startMs = parseVttTimestamp(parts[0].trim())
                    val endMs = parseVttTimestamp(parts[1].trim().substringBefore(" "))
                    if (startMs >= 0L && endMs > startMs) {
                        val textLines = mutableListOf<String>()
                        i++
                        while (i < lines.size && lines[i].isNotBlank()) {
                            val cleaned = lines[i].trim().replace(Regex("<[^>]+>"), "")
                            if (cleaned.isNotEmpty()) textLines.add(cleaned)
                            i++
                        }
                        if (textLines.isNotEmpty()) {
                            cues.add(
                                SubtitleCue(
                                    startMs = startMs,
                                    endMs = endMs,
                                    text = textLines.joinToString("\n"),
                                ),
                            )
                        }
                        continue
                    }
                }
            }
            i++
        }
        return cues.sortedBy { it.startMs }
    }

    private fun parseVttTimestamp(ts: String): Long {
        val clean = ts.trim().replace(',', '.')
        val hms = clean.split(":")
        return runCatching {
            when (hms.size) {
                3 -> {
                    val h = hms[0].toLong()
                    val m = hms[1].toLong()
                    val secParts = hms[2].split(".")
                    val s = secParts[0].toLong()
                    val ms = if (secParts.size > 1) secParts[1].padEnd(3, '0').take(3).toLong() else 0L
                    ((h * 3600L) + (m * 60L) + s) * 1000L + ms
                }
                2 -> {
                    val m = hms[0].toLong()
                    val secParts = hms[1].split(".")
                    val s = secParts[0].toLong()
                    val ms = if (secParts.size > 1) secParts[1].padEnd(3, '0').take(3).toLong() else 0L
                    ((m * 60L) + s) * 1000L + ms
                }
                else -> -1L
            }
        }.getOrDefault(-1L)
    }

    /**
     * Parses a Bilibili `x/player/wbi/v2` `data.subtitle.subtitles` JSON array into sorted
     * [SubtitleTrackOption] items, marking `ai-` prefix or `type == 1` as AI-generated.
     */
    fun parseBiliSubtitleList(
        subtitlesArray: JSONArray?,
        preferredLang: String,
    ): List<SubtitleTrackOption> {
        if (subtitlesArray == null || subtitlesArray.length() == 0) return emptyList()
        val list = buildList(subtitlesArray.length()) {
            for (i in 0 until subtitlesArray.length()) {
                val obj = subtitlesArray.optJSONObject(i) ?: continue
                var url = obj.optString("subtitle_url", "").trim()
                if (url.isBlank()) continue
                if (url.startsWith("//")) url = "https:$url"
                val lan = obj.optString("lan", "").trim()
                val lanDoc = obj.optString("lan_doc", lan).trim().ifBlank { lan }
                val type = obj.optInt("type", 0)
                val isAi = lan.startsWith("ai-", ignoreCase = true) || type == 1
                val displayLabel = if (isAi && !lanDoc.contains("AI", ignoreCase = true)) {
                    "$lanDoc [AI]"
                } else {
                    lanDoc
                }
                val id = obj.optString("id_str", obj.optLong("id", i.toLong()).toString()).ifBlank { "$lan-$i" }
                add(
                    SubtitleTrackOption(
                        id = id,
                        label = displayLabel,
                        languageCode = lan.removePrefix("ai-"),
                        url = url,
                        format = "bili_json",
                        isAiGenerated = isAi,
                        isTranslated = false,
                        sourceKind = SubtitleSourceKind.BILI,
                    ),
                )
            }
        }
        return sortTracksForLocale(list, preferredLang)
    }

    /**
     * Maps YouTube `PlaySession.subtitleTracks` to [SubtitleTrackOption] items,
     * including locale-aligned AI auto-translation tracks when available.
     */
    fun buildYouTubeSubtitleOptions(
        tracks: List<OmniSubtitleTrack>,
        preferredLang: String,
    ): List<SubtitleTrackOption> {
        if (tracks.isEmpty()) return emptyList()
        val options = mutableListOf<SubtitleTrackOption>()
        for (t in tracks) {
            val nativeUrl = when {
                t.json3Url.isNotBlank() -> t.json3Url
                t.vttUrl.isNotBlank() -> t.vttUrl
                else -> t.baseUrl
            }
            val nativeFmt = if (t.json3Url.isNotBlank() || nativeUrl.contains("json3")) "json3" else "vtt"
            if (nativeUrl.isNotBlank()) {
                val label = if (t.isAutoGenerated && !t.label.contains("AI", ignoreCase = true)) {
                    "${t.label} [AI]"
                } else {
                    t.label.ifBlank { t.languageCode }
                }
                options.add(
                    SubtitleTrackOption(
                        id = t.id,
                        label = label,
                        languageCode = t.languageCode,
                        url = nativeUrl,
                        format = nativeFmt,
                        isAiGenerated = t.isAutoGenerated,
                        isTranslated = false,
                        sourceKind = SubtitleSourceKind.YOUTUBE,
                    ),
                )
            }
            if (t.isTranslatable && (t.translatedJson3Url.isNotBlank() || t.translatedVttUrl.isNotBlank())) {
                val trUrl = if (t.translatedJson3Url.isNotBlank()) t.translatedJson3Url else t.translatedVttUrl
                val trFmt = if (t.translatedJson3Url.isNotBlank()) "json3" else "vtt"
                val target = t.targetLang.ifBlank { preferredLang }
                options.add(
                    SubtitleTrackOption(
                        id = "${t.id}_tr_$target",
                        label = "AI 自動翻譯 ($target)",
                        languageCode = target,
                        url = trUrl,
                        format = trFmt,
                        isAiGenerated = true,
                        isTranslated = true,
                        sourceKind = SubtitleSourceKind.YOUTUBE,
                    ),
                )
            }
        }
        return sortTracksForLocale(options, preferredLang)
    }

    /**
     * Sorts subtitle tracks by locale match and prioritizes manual CC over AI-generated tracks.
     */
    fun sortTracksForLocale(
        tracks: List<SubtitleTrackOption>,
        preferredLang: String,
    ): List<SubtitleTrackOption> {
        val normPref = preferredLang.trim().lowercase().replace('_', '-')
        val prefBase = normPref.substringBefore('-')
        fun rank(t: SubtitleTrackOption): Int {
            val lang = t.languageCode.trim().lowercase().replace('_', '-')
            val base = lang.substringBefore('-')
            val langScore = when {
                lang == normPref -> 0
                normPref == "zh-hk" && (lang == "zh-hant" || lang == "zh-tw" || lang == "yue") -> 1
                normPref == "zh-tw" && (lang == "zh-hant" || lang == "zh-hk") -> 1
                normPref == "zh-cn" && (lang == "zh-hans" || lang == "zh") -> 1
                base == prefBase -> 2
                base == "zh" -> 3
                base == "en" -> 4
                else -> 5
            }
            val aiPenalty = if (t.isTranslated) 20 else if (t.isAiGenerated) 10 else 0
            return langScore * 100 + aiPenalty
        }
        return tracks.sortedBy(::rank)
    }

    /**
     * O(log n) binary search for the active cue text at [positionMs].
     * Assumes [cues] is sorted ascending by [SubtitleCue.startMs].
     */
    fun findActiveCueText(cues: List<SubtitleCue>, positionMs: Long): String? {
        if (cues.isEmpty() || positionMs < 0L) return null
        var low = 0
        var high = cues.lastIndex
        var candidate = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            if (cues[mid].startMs <= positionMs) {
                candidate = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        if (candidate < 0) return null
        val cue = cues[candidate]
        if (positionMs <= cue.endMs) return cue.text
        // Check immediate predecessor in case of overlapping cues with longer endMs
        if (candidate > 0 && positionMs <= cues[candidate - 1].endMs) {
            return cues[candidate - 1].text
        }
        return null
    }
}

/**
 * Dependency-free minimal JSON parser so [SubtitleEngine.parseBiliJson] and
 * [SubtitleEngine.parseYouTubeJson3] execute identically in Android runtime and JVM unit tests.
 */
private object MiniJson {
    fun parse(input: String): Any? = Parser(input).parseValue()

    private class Parser(private val s: String) {
        private var i = 0

        fun parseValue(): Any? {
            skipWs()
            if (i >= s.length) return null
            return when (s[i]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> consume("true", true)
                'f' -> consume("false", false)
                'n' -> consume("null", null)
                else -> parseNumber()
            }
        }

        private fun parseObject(): Map<String, Any?> {
            i++ // skip '{'
            val map = LinkedHashMap<String, Any?>()
            skipWs()
            if (i < s.length && s[i] == '}') {
                i++
                return map
            }
            while (i < s.length) {
                skipWs()
                val key = parseString()
                skipWs()
                if (i < s.length && s[i] == ':') i++
                val value = parseValue()
                map[key] = value
                skipWs()
                if (i < s.length && s[i] == ',') {
                    i++
                } else {
                    if (i < s.length && s[i] == '}') i++
                    break
                }
            }
            return map
        }

        private fun parseArray(): List<Any?> {
            i++ // skip '['
            val list = ArrayList<Any?>()
            skipWs()
            if (i < s.length && s[i] == ']') {
                i++
                return list
            }
            while (i < s.length) {
                list.add(parseValue())
                skipWs()
                if (i < s.length && s[i] == ',') {
                    i++
                } else {
                    if (i < s.length && s[i] == ']') i++
                    break
                }
            }
            return list
        }

        private fun parseString(): String {
            if (i < s.length && s[i] == '"') i++
            val sb = StringBuilder()
            while (i < s.length) {
                val c = s[i++]
                if (c == '"') return sb.toString()
                if (c == '\\' && i < s.length) {
                    when (val esc = s[i++]) {
                        '"', '\\', '/' -> sb.append(esc)
                        'b' -> sb.append('\b')
                        'f' -> sb.append('\u000C')
                        'n' -> sb.append('\n')
                        'r' -> sb.append('\r')
                        't' -> sb.append('\t')
                        'u' -> if (i + 4 <= s.length) {
                            val code = s.substring(i, i + 4).toInt(16)
                            sb.append(code.toChar())
                            i += 4
                        }
                        else -> sb.append(esc)
                    }
                } else {
                    sb.append(c)
                }
            }
            return sb.toString()
        }

        private fun parseNumber(): Number {
            val start = i
            while (i < s.length && (s[i].isDigit() || s[i] in "-+.eE")) i++
            val token = s.substring(start, i)
            return if (token.contains('.') || token.contains('e') || token.contains('E')) {
                token.toDouble()
            } else {
                token.toLong()
            }
        }

        private fun consume(literal: String, value: Any?): Any? {
            if (s.startsWith(literal, i)) i += literal.length
            return value
        }

        private fun skipWs() {
            while (i < s.length && s[i].isWhitespace()) i++
        }
    }
}
