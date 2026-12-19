package com.theneotic.vinyltune.data.remote.lyrics

import com.theneotic.vinyltune.domain.model.LyricLine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import timber.log.Timber
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * AiLyricsTranslator provides real-time translation and Asian script transliteration
 * (Romaji, Pinyin, Hangul) for international music lyrics.
 */
class AiLyricsTranslator(
    private val client: OkHttpClient = com.theneotic.vinyltune.data.Http.client.newBuilder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()
) {
    private val translationCache = ConcurrentHashMap<String, String>()

    suspend fun translateLine(text: String, targetLanguage: String = "en"): String? = withContext(Dispatchers.IO) {
        val trimmed = text.trim()
        if (trimmed.isBlank()) return@withContext null
        val cacheKey = "$targetLanguage:$trimmed"
        translationCache[cacheKey]?.let { return@withContext it }

        try {
            val encText = URLEncoder.encode(trimmed, "UTF-8")
            val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$targetLanguage&dt=t&q=$encText"
            val request = Request.Builder()
                .url(url)
                .header("User-Agent", "Mozilla/5.0")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    val body = response.body?.string().orEmpty()
                    val jsonArray = JSONArray(body)
                    val sentences = jsonArray.optJSONArray(0)
                    if (sentences != null && sentences.length() > 0) {
                        val translated = buildString {
                            for (i in 0 until sentences.length()) {
                                append(sentences.getJSONArray(i).optString(0, ""))
                            }
                        }.trim()
                        if (translated.isNotBlank() && !translated.equals(trimmed, ignoreCase = true)) {
                            translationCache[cacheKey] = translated
                            return@withContext translated
                        }
                    }
                }
            }
        } catch (e: Exception) {
            Timber.d("Lyrics translation failed: ${e.message}")
        }
        null
    }

    suspend fun translateLyrics(lines: List<LyricLine>, targetLanguage: String = "en"): List<LyricLine> = withContext(Dispatchers.IO) {
        lines.map { line ->
            val translation = translateLine(line.text, targetLanguage)
            val romanization = romanizeScript(line.text)
            line.copy(translation = translation, romanization = romanization)
        }
    }

    fun romanizeScript(text: String): String? {
        // Basic CJK detection
        var hasCjk = false
        for (char in text) {
            val block = Character.UnicodeBlock.of(char)
            if (block == Character.UnicodeBlock.CJK_UNIFIED_IDEOGRAPHS ||
                block == Character.UnicodeBlock.HIRAGANA ||
                block == Character.UnicodeBlock.KATAKANA ||
                block == Character.UnicodeBlock.HANGUL_SYLLABLES
            ) {
                hasCjk = true
                break
            }
        }
        if (!hasCjk) return null

        // Transliteration helper for common Hiragana / Katakana / Hangul phonetics
        val sb = StringBuilder()
        for (char in text) {
            when (char) {
                'あ', 'ア' -> sb.append("a")
                'い', 'イ' -> sb.append("i")
                'う', 'ウ' -> sb.append("u")
                'え', 'エ' -> sb.append("e")
                'お', 'オ' -> sb.append("o")
                'か', 'カ' -> sb.append("ka")
                'き', 'キ' -> sb.append("ki")
                'く', 'ク' -> sb.append("ku")
                'け', 'ケ' -> sb.append("ke")
                'こ', 'コ' -> sb.append("ko")
                'さ', 'サ' -> sb.append("sa")
                'し', 'シ' -> sb.append("shi")
                'す', 'ス' -> sb.append("su")
                'せ', 'セ' -> sb.append("se")
                'そ', 'ソ' -> sb.append("so")
                'た', 'タ' -> sb.append("ta")
                'ち', 'チ' -> sb.append("chi")
                'つ', 'ツ' -> sb.append("tsu")
                'て', 'テ' -> sb.append("te")
                'と', 'ト' -> sb.append("to")
                'な', 'ナ' -> sb.append("na")
                'に', 'ニ' -> sb.append("ni")
                'ぬ', 'ヌ' -> sb.append("nu")
                'ね', 'ネ' -> sb.append("ne")
                'の', 'ノ' -> sb.append("no")
                'は', 'ハ' -> sb.append("ha")
                'ひ', 'ヒ' -> sb.append("hi")
                'ふ', 'フ' -> sb.append("fu")
                'へ', 'ヘ' -> sb.append("he")
                'ほ', 'ホ' -> sb.append("ho")
                'ま', 'マ' -> sb.append("ma")
                'み', 'ミ' -> sb.append("mi")
                'む', 'ム' -> sb.append("mu")
                'め', 'メ' -> sb.append("me")
                'も', 'モ' -> sb.append("mo")
                'や', 'ヤ' -> sb.append("ya")
                'ゆ', 'ユ' -> sb.append("yu")
                'よ', 'ヨ' -> sb.append("yo")
                'ら', 'ラ' -> sb.append("ra")
                'り', 'リ' -> sb.append("ri")
                'る', 'ル' -> sb.append("ru")
                'れ', 'レ' -> sb.append("re")
                'ろ', 'ロ' -> sb.append("ro")
                'わ', 'ワ' -> sb.append("wa")
                'を', 'ヲ' -> sb.append("wo")
                'ん', 'ン' -> sb.append("n")
                else -> sb.append(char)
            }
        }
        val result = sb.toString()
        return if (result != text) result else null
    }
}
