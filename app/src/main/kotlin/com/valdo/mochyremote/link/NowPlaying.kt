// NowPlaying.kt
// The shape of the computer's /now answer, as the official app reads it in link/remote/RemoteState.kt (Mochy Music, GPL-3.0).

package com.valdo.mochyremote.link

import androidx.compose.runtime.Immutable
import org.json.JSONObject

@Immutable
data class Song(
    val id: String,
    val title: String,
    val artists: String,
    val album: String?,
    val thumbnail: String?,
    // seconds, zero when the computer didn't say
    val duration: Int,
) {
    companion object {
        fun fromJson(json: JSONObject): Song? {
            val id = json.optString("id").takeIf { it.isNotBlank() } ?: return null
            val artists = json.optJSONArray("artists")
            val names = (0 until (artists?.length() ?: 0)).mapNotNull { i ->
                artists?.optJSONObject(i)?.optString("name")?.takeIf { it.isNotBlank() && it != "null" }
            }
            return Song(
                id = id,
                title = json.optString("title").ifBlank { "—" },
                artists = names.joinToString(", "),
                album = json.optJSONObject("album")?.optString("title")?.takeIf { it.isNotBlank() && it != "null" },
                thumbnail = json.optString("thumbnailUrl").takeIf { it.isNotBlank() && it != "null" },
                duration = json.optInt("duration", 0).coerceAtLeast(0),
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
