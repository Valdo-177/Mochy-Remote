// NowPlaying.kt
// The shape of the computer's /now answer, as the official app reads it in link/remote/RemoteState.kt (Mochy Music, GPL-3.0).

package com.valdo.mochyremote.link

import androidx.compose.runtime.Immutable
import org.json.JSONArray
import org.json.JSONObject

@Immutable
data class Artist(val id: String?, val name: String)

@Immutable
data class Song(
    val id: String,
    val title: String,
    val artistList: List<Artist>,
    val album: String?,
    val albumId: String?,
    val thumbnail: String?,
    // seconds, zero when the computer didn't say
    val duration: Int,
    val explicit: Boolean = false,
) {
    val artists: String get() = artistList.joinToString(", ") { it.name }

    // the shape the computer's /play, /next and /queue take, the same one /now answers with
    fun toWire(): JSONObject = JSONObject()
        .put("id", id)
        .put("title", title)
        .put("duration", if (duration > 0) duration else -1)
        .put("thumbnailUrl", thumbnail ?: JSONObject.NULL)
        .put("explicit", explicit)
        .put("artists", JSONArray().apply { artistList.forEach { put(JSONObject().put("id", it.id ?: JSONObject.NULL).put("name", it.name)) } })
        .put("album", if (album != null && albumId != null) JSONObject().put("id", albumId).put("title", album) else JSONObject.NULL)

    companion object {
        // reads a song as /now sends it (thumbnailUrl, album.title) and as the library export stores it (thumbnail, album.name)
        fun fromJson(json: JSONObject): Song? {
            val id = json.optString("id").takeIf { it.isNotBlank() } ?: return null
            val artists = json.optJSONArray("artists")
            val list = (0 until (artists?.length() ?: 0)).mapNotNull { i ->
                val artist = artists?.optJSONObject(i) ?: return@mapNotNull null
                val name = artist.optString("name").takeIf { it.isNotBlank() && it != "null" } ?: return@mapNotNull null
                Artist(artist.optString("id").takeIf { it.isNotBlank() && it != "null" }, name)
            }
            val album = json.optJSONObject("album")
            val thumb = listOf(json.optString("thumbnailUrl"), json.optString("thumbnail"))
                .firstOrNull { it.startsWith("http") }
            return Song(
                id = id,
                title = json.optString("title").ifBlank { "—" },
                artistList = list,
                album = album?.let { it.optString("title").ifBlank { it.optString("name") } }?.takeIf { it.isNotBlank() && it != "null" },
                albumId = album?.optString("id")?.takeIf { it.isNotBlank() && it != "null" },
                thumbnail = thumb,
                duration = json.optInt("duration", 0).coerceAtLeast(0),
                explicit = json.optBoolean("explicit"),
            )
        }
    }
}

@Immutable
data class QueueItem(val index: Int, val song: Song)

// what the computer said it plays, and when it said it, so the seek bar can run on between asks
@Immutable
data class NowPlaying(
    val song: Song?,
    val playing: Boolean,
    val position: Long,
    val duration: Long,
    val liked: Boolean,
    val shuffle: Boolean,
    val repeat: Boolean,
    // 0 to 1, null from a computer too old to say
    val volume: Float?,
    val index: Int,
    val upNext: List<QueueItem>,
    val readAt: Long,
) {
    // where the song is now, carried on from the last answer while it plays
    fun positionAt(now: Long): Long {
        if (!playing) return position
        val moved = position + (now - readAt)
        return if (duration > 0) moved.coerceAtMost(duration) else moved
    }

    companion object {
        fun fromJson(json: JSONObject, readAt: Long): NowPlaying {
            val queue = json.optJSONArray("upNext")
            return NowPlaying(
                song = json.optJSONObject("song")?.let(Song::fromJson),
                playing = json.optBoolean("playing"),
                position = json.optLong("position"),
                duration = json.optLong("duration"),
                liked = json.optBoolean("liked"),
                shuffle = json.optBoolean("shuffle"),
                repeat = json.optInt("repeat", 0) != 0,
                volume = if (json.has("volume") && !json.isNull("volume")) json.optDouble("volume").toFloat().coerceIn(0f, 1f) else null,
                index = json.optInt("index"),
                upNext = (0 until (queue?.length() ?: 0)).mapNotNull { i ->
                    val item = queue?.optJSONObject(i) ?: return@mapNotNull null
                    val song = item.optJSONObject("song")?.let(Song::fromJson) ?: return@mapNotNull null
                    QueueItem(item.optInt("index"), song)
                },
                readAt = readAt,
            )
        }
    }
}
