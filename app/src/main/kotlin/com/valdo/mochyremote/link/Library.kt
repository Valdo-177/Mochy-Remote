package com.valdo.mochyremote.link

import androidx.compose.runtime.Immutable
import org.json.JSONObject

// one list the remote can open and play: a playlist made in Mochy, the liked songs, or what played lately
@Immutable
data class SongList(
    val id: String,
    val name: String,
    val songs: List<Song>,
    // a picture of its own (an http link or a data: uri), the first song's cover otherwise
    val cover: String? = null,
    val kind: Kind = Kind.Playlist,
) {
    enum class Kind { Liked, Recent, Playlist }

    val picture: String? get() = cover ?: songs.firstOrNull { it.thumbnail != null }?.thumbnail
}

// the computer's library as /library.json gives it to a paired device
@Immutable
data class Library(val lists: List<SongList>, val songs: List<Song>) {
    companion object {
        fun fromJson(json: JSONObject): Library {
            val byId = LinkedHashMap<String, Song>()
            json.optJSONArray("songs")?.let { array ->
                for (i in 0 until array.length()) {
                    array.optJSONObject(i)?.let(Song::fromJson)?.let { byId[it.id] = it }
                }
            }
            fun songsOf(ids: List<String>) = ids.mapNotNull { byId[it] }

            // the newest like first, the way Mochy lists them
            val liked = json.optJSONArray("liked")?.let { array ->
                (0 until array.length()).mapNotNull { array.optJSONObject(it) }
                    .sortedByDescending { it.optLong("at") }
                    .map { it.optString("id") }
            }.orEmpty()

            // the last plays, each song once, newest first
            val recent = json.optJSONArray("events")?.let { array ->
                (0 until array.length()).mapNotNull { array.optJSONObject(it) }
                    .sortedByDescending { it.optLong("at") }
                    .map { it.optString("songId") }
                    .distinct()
                    .take(100)
            }.orEmpty()

            val playlists = json.optJSONArray("playlists")?.let { array ->
                (0 until array.length()).mapNotNull { i ->
                    val list = array.optJSONObject(i) ?: return@mapNotNull null
                    val ids = list.optJSONArray("songIds")?.let { s -> (0 until s.length()).map { s.optString(it) } }.orEmpty()
                    val cover = list.optString("cover").takeIf { it.startsWith("http") || it.startsWith("data:") }
                    SongList(list.optString("id"), list.optString("name").ifBlank { "Playlist" }, songsOf(ids), cover)
                }
            }.orEmpty()

            val lists = buildList {
                if (liked.isNotEmpty()) add(SongList("liked", "Me gusta", songsOf(liked), kind = SongList.Kind.Liked))
                if (recent.isNotEmpty()) add(SongList("recent", "Escuchado hace poco", songsOf(recent), kind = SongList.Kind.Recent))
                addAll(playlists.filter { it.songs.isNotEmpty() })
            }
            return Library(lists, byId.values.toList())
        }
    }
}
