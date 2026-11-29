package app.bahaplus.tv.core

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.URI
import java.net.URLDecoder

object OfficialSite {
    const val HOME = "https://ani.gamer.com.tw/"
    const val ORIGIN = "https://ani.gamer.com.tw"
    const val API = "https://api.gamer.com.tw"
    /** Single browser identity for every gamer.com.tw/bahamut.com.tw request and WebView. */
    const val USER_AGENT = "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 " +
        "(KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
    private val identifier = Regex("^[0-9]{1,10}$")
    fun validId(id: String) = identifier.matches(id)
    fun allowedNavigation(raw: String): Boolean = runCatching {
        val uri = URI(raw)
        val host = uri.host?.lowercase() ?: return false
        uri.scheme == "https" && uri.rawUserInfo == null && (uri.port == -1 || uri.port == 443) &&
            (host == "gamer.com.tw" || host.endsWith(".gamer.com.tw"))
    }.getOrDefault(false)
    fun trusted(raw: String): Boolean = runCatching {
        val uri = URI(raw)
        allowedNavigation(raw) && uri.host == "ani.gamer.com.tw"
    }.getOrDefault(false)
    fun image(raw: String): Boolean = runCatching {
        val uri = URI(raw)
        uri.scheme == "https" && uri.host?.endsWith(".bahamut.com.tw") == true &&
            uri.rawUserInfo == null && (uri.port == -1 || uri.port == 443) && raw.length <= 4096
    }.getOrDefault(false)
    fun media(raw: String): Boolean = runCatching {
        val uri = URI(raw)
        uri.scheme == "https" && uri.host == "bahamut.akamaized.net" &&
            uri.rawUserInfo == null && (uri.port == -1 || uri.port == 443) &&
            uri.fragment == null && uri.path.endsWith(".m3u8", true) && raw.length <= 4096
    }.getOrDefault(false)
    /** Preserve decodeURIComponent semantics where literal '+' stays '+'. */
    fun decodeUriComponent(raw: String): String? = runCatching {
        URLDecoder.decode(raw.replace("+", "%2B"), "UTF-8")
    }.getOrNull()
    fun limitKeyword(raw: String, maxCodePoints: Int = 100): String =
        raw.trim().codePoints().limit(maxCodePoints.toLong()).toArray().let { String(it, 0, it.size) }
}

data class Anime(
    val id: String,
    val title: String,
    val cover: String,
    val episodeLabel: String = "",
    val latestVideoId: String = "",
    val sections: List<String> = emptyList(),
    /** Taipei weekday of the next episode: 0 Sunday through 6 Saturday. */
    val updateDay: Int? = null,
    /** Taipei broadcast time as "HH:mm". */
    val updateTime: String? = null
) {
    init {
        require(updateDay == null || updateDay in 0..6)
        require(updateTime == null || clock.matches(updateTime))
    }
    companion object {
        private val clock = Regex("^(?:[01][0-9]|2[0-3]):[0-5][0-9]$")
        /** Invalid or absent official times are dropped; the schedule omits them instead of failing. */
        fun scheduleTime(raw: String): String? = raw.takeIf { clock.matches(it) }
        fun parse(json: JSONObject): Anime {
            val id = json.getString("id")
            val title = json.getString("title").trim()
            val cover = json.getString("cover")
            val video = json.optString("latestVideoId").takeIf { OfficialSite.validId(it) }.orEmpty()
            require(OfficialSite.validId(id) && title.isNotEmpty() && title.length < 500 && OfficialSite.image(cover))
            return Anime(id, title, cover, json.optString("episodeLabel").take(200), video,
                json.optJSONArray("sections")?.strings().orEmpty(),
                json.optInt("updateDay", -1).takeIf { it in 0..6 },
                scheduleTime(json.optString("updateTime")))
        }
    }
}

/** Anonymous weekly schedule derived from the official "newAnime" rows. */
object UpdateSchedule {
    private val taipei = java.util.TimeZone.getTimeZone("GMT+8")
    /** Today's Taipei weekday, 0 Sunday through 6 Saturday, matching Anime.updateDay. */
    fun weekday(now: Long = System.currentTimeMillis()): Int {
        val calendar = java.util.Calendar.getInstance(taipei)
        calendar.timeInMillis = now
        return (calendar.get(java.util.Calendar.DAY_OF_WEEK) + 6) % 7
    }
    /** Current Taipei clock in minutes since 00:00 (0..1439). */
    fun taipeiMinutesOfDay(now: Long = System.currentTimeMillis()): Int {
        val calendar = java.util.Calendar.getInstance(taipei)
        calendar.timeInMillis = now
        return calendar.get(java.util.Calendar.HOUR_OF_DAY) * 60 + calendar.get(java.util.Calendar.MINUTE)
    }
    fun parseMinutes(time: String?): Int? {
        if (time == null || time.length != 5 || time[2] != ':') return null
        val hour = time.substring(0, 2).toIntOrNull() ?: return null
        val minute = time.substring(3, 5).toIntOrNull() ?: return null
        return if (hour in 0..23 && minute in 0..59) hour * 60 + minute else null
    }
    fun day(catalog: List<Anime>, weekday: Int): List<Anime> {
        require(weekday in 0..6)
        return catalog.filter { it.updateDay == weekday && "season" in it.sections }
            .sortedWith(compareBy(nullsLast()) { it.updateTime })
    }
}

data class Episode(val id: String, val label: String)

/** Distribution is ordered from one to five stars. Counts always come from the official API. */
data class RatingSummary(val average: Double, val count: Int, val distribution: List<Int>) {
    init {
        require(average.isFinite() && average in 0.0..5.0 && count >= 0)
        require(distribution.size == 5 && distribution.all { it >= 0 })
        require(distribution.sumOf { it.toLong() } == count.toLong())
        require(if (count == 0) average == 0.0 else average >= 1.0)
    }
}

data class AnimeDetail(
    val animeId: String,
    val title: String,
    val description: String,
    val poster: String?,
    val episodes: List<Episode>,
    val metadata: List<Pair<String, String>>,
    val score: Double? = null,
    val ratingFanId: String? = null,
    val rating: RatingSummary? = null
)

data class WatchEntry(val anime: Anime, val videoId: String, val label: String, val progress: Double?, val progressLabel: String) {
    companion object {
        fun parse(json: JSONObject): WatchEntry {
            val video = json.getString("videoId")
            require(OfficialSite.validId(video))
            val progress = if (json.has("progress") && !json.isNull("progress")) json.getDouble("progress") else null
            require(progress == null || (progress.isFinite() && progress in 0.0..1.0))
            return WatchEntry(Anime.parse(json.getJSONObject("anime")), video, json.optString("episodeLabel").take(200),
                progress, json.optString("progressLabel").take(200))
        }
    }
}

fun JSONArray.strings(): List<String> = (0 until length()).map { getString(it) }

internal inline fun InputStream.readBytesLimited(
    maxBytes: Int,
    checkActive: () -> Unit = {},
    onOverflow: () -> Nothing = { throw IllegalArgumentException("Response too large") }
): ByteArray {
    val output = ByteArrayOutputStream()
    val buffer = ByteArray(8192)
    while (true) {
        checkActive()
        val count = read(buffer)
        if (count < 0) break
        if (output.size() + count > maxBytes) onOverflow()
        output.write(buffer, 0, count)
    }
    return output.toByteArray()
}
