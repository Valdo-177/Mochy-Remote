package com.valdo.mochyremote.link

import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlin.math.abs

// one line of a song's words, and when it's sung (ms); a plain text has no times
@Immutable
data class LyricLine(val atMs: Long, val text: String)

@Immutable
data class Lyrics(val lines: List<LyricLine>, val synced: Boolean) {
    // the line being sung at this point of the song, -1 before the first
    fun lineAt(positionMs: Long): Int {
        if (!synced) return -1
        var found = -1
        for (i in lines.indices) {
            if (lines[i].atMs <= positionMs) found = i else break
        }
        return found
    }
}

// the words come from LRCLIB, the same free database Mochy on the computer asks first
object LyricsSource {
    private const val Base = "https://lrclib.net/api"
    private const val Agent = "MochyRemote/0.2 (https://github.com/Valdo-177/Mochy-Remote)"
    private val cache = HashMap<String, Lyrics?>()

    suspend fun find(song: Song): Lyrics? {
        synchronized(cache) { if (cache.containsKey(song.id)) return cache[song.id] }
        val found = withContext(Dispatchers.IO) { runCatching { lookup(song) }.getOrNull() }
        synchronized(cache) { cache[song.id] = found }
        return found
    }

    private fun lookup(song: Song): Lyrics? {
        val title = cleanTitle(song.title)
        val artist = song.artistList.firstOrNull()?.name.orEmpty()
        // the exact match first: title, artist and length together
        if (song.duration > 0 && artist.isNotBlank()) {
            val params = mutableMapOf("track_name" to title, "artist_name" to artist, "duration" to song.duration.toString())
            song.album?.let { params["album_name"] = it }
            get("/get", params)?.let { JSONObject(it) }?.let(::fromTrack)?.let { return it }
        }
        // then a search, keeping the closest length and preferring words with times
        val attempts = listOf(
            mapOf("track_name" to title, "artist_name" to artist),
            mapOf("q" to "$artist $title".trim()),
        )
        for (params in attempts) {
            val array = get("/search", params)?.let { runCatching { JSONArray(it) }.getOrNull() } ?: continue
            val tracks = (0 until array.length()).mapNotNull { array.optJSONObject(it) }
            if (tracks.isEmpty()) continue
            val close = tracks.filter { song.duration <= 0 || abs(it.optDouble("duration", 0.0) - song.duration) <= 5 }
            val pick = close.firstOrNull { it.optString("syncedLyrics").isNotBlank() && it.optString("syncedLyrics") != "null" }
                ?: close.firstOrNull()
                ?: continue
            fromTrack(pick)?.let { return it }
        }
        return null
    }

    private fun fromTrack(track: JSONObject): Lyrics? {
        val synced = track.optString("syncedLyrics").takeIf { it.isNotBlank() && it != "null" }
        if (synced != null) parseLrc(synced)?.let { return it }
        val plain = track.optString("plainLyrics").takeIf { it.isNotBlank() && it != "null" } ?: return null
        return Lyrics(plain.lines().map { LyricLine(0, it.trim()) }, synced = false)
    }

    private val Stamp = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

    // "[01:23.45] words", where a line can carry several times
    private fun parseLrc(text: String): Lyrics? {
        val lines = mutableListOf<LyricLine>()
        for (raw in text.lines()) {
            val stamps = Stamp.findAll(raw).toList()
            if (stamps.isEmpty()) continue
            val words = raw.substring(stamps.last().range.last + 1).trim()
            for (stamp in stamps) {
                val (m, s, f) = stamp.destructured
                val fraction = when (f.length) { 0 -> 0L; 1 -> f.toLong() * 100; 2 -> f.toLong() * 10; else -> f.take(3).toLong() }
                lines += LyricLine(m.toLong() * 60_000 + s.toLong() * 1000 + fraction, words)
            }
        }
        if (lines.isEmpty()) return null
        return Lyrics(lines.sortedBy { it.atMs }, synced = true)
    }

    // "Song (Official Video)" and "Song [Lyrics]" are found as "Song"
    private fun cleanTitle(title: String): String =
        title.replace(Regex("""\s*[(\[][^)\]]*(official|video|audio|lyric|visuali[sz]er|remaster|letra|en vivo|live)[^)\]]*[)\]]""", RegexOption.IGNORE_CASE), "")
            .trim()
            .ifBlank { title }

    private fun get(path: String, params: Map<String, String>): String? {
        val query = params.entries.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" }
        val connection = URL("$Base$path?$query").openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = 5_000
            connection.readTimeout = 10_000
            connection.setRequestProperty("User-Agent", Agent)
            if (connection.responseCode != 200) null else connection.inputStream.use { it.readBytes().toString(Charsets.UTF_8) }
        } finally {
            connection.disconnect()
        }
    }
}
