package com.valdo.mochyremote.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.valdo.mochyremote.link.Library
import com.valdo.mochyremote.link.LibraryState
import com.valdo.mochyremote.link.Remote
import com.valdo.mochyremote.link.Song
import com.valdo.mochyremote.link.SongList
import java.text.Normalizer

// the computer's playlists, liked songs and recent plays, searched and played from here
@Composable
fun LibraryPane(remote: Remote) {
    val state by remote.library.collectAsState()
    LaunchedEffect(Unit) { remote.loadLibrary() }
    var openId by rememberSaveable { mutableStateOf<String?>(null) }
    var query by rememberSaveable { mutableStateOf("") }

    when (val shown = state) {
        LibraryState.Idle, LibraryState.Loading -> Loading("Trayendo tu biblioteca del PC…")
        is LibraryState.Failed -> Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text(shown.message, color = Dim, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 24.dp))
            Spacer(Modifier.height(12.dp))
            PillButton("Reintentar", RemoteIcons.Refresh) { remote.loadLibrary(force = true) }
        }
        is LibraryState.Ready -> {
            val open = shown.library.lists.firstOrNull { it.id == openId }
            if (open != null) {
                ListView(open, remote, onBack = { openId = null })
            } else {
                Browse(shown.library, query, onQuery = { query = it }, remote, onOpen = { openId = it.id })
            }
        }
    }
}

@Composable
private fun Browse(library: Library, query: String, onQuery: (String) -> Unit, remote: Remote, onOpen: (SongList) -> Unit) {
    val needle = fold(query.trim())
    val lists = if (needle.isEmpty()) library.lists else library.lists.filter { fold(it.name).contains(needle) }
    // a search also finds songs anywhere in the library, by title, artist or album
    val songs = if (needle.length < 2) emptyList() else library.songs.filter {
        fold(it.title).contains(needle) || fold(it.artists).contains(needle) || fold(it.album.orEmpty()).contains(needle)
    }.take(60)

    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SearchField(query, onQuery, Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            RoundButton(RemoteIcons.Refresh, "Actualizar biblioteca", { remote.loadLibrary(force = true) }, size = 44.dp, iconSize = 22.dp, tint = Dim)
        }
        Spacer(Modifier.height(12.dp))
        LazyVerticalGrid(
            columns = GridCells.Adaptive(104.dp),
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            if (lists.isEmpty() && songs.isEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        if (needle.isEmpty()) "Tu biblioteca del PC está vacía." else "Nada coincide con \"$query\".",
                        color = Dim, fontSize = 15.sp, modifier = Modifier.padding(8.dp),
                    )
                }
            }
            items(lists, key = { it.id }) { list -> ListCard(list, onClick = { onOpen(list) }) }
            if (songs.isNotEmpty()) {
                item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Canciones", top = 8.dp) }
                items(songs.size, span = { GridItemSpan(maxLineSpan) }) { i ->
                    val song = songs[i]
                    SongRow(
                        song,
                        // a song found by search plays with the other results after it
                        onClick = { remote.play(songs, i, title = "Búsqueda") },
                        trailing = { QueueButton(song, remote) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ListCard(list: SongList, onClick: () -> Unit) {
    val cover = rememberCover(list.picture, px = 300)
    Column(Modifier.focusRing(RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).padding(4.dp)) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(
                when (list.kind) {
                    SongList.Kind.Liked -> Brush.linearGradient(listOf(Color(0xFFFF5C8A), Color(0xFF7B2FF7)))
                    SongList.Kind.Recent -> Brush.linearGradient(listOf(Color(0xFF3A86FF), Color(0xFF1B263B)))
                    SongList.Kind.Playlist -> SolidColor(Glass)
                },
            ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                list.kind == SongList.Kind.Liked -> Icon(RemoteIcons.Heart, contentDescription = null, tint = Color.White, modifier = Modifier.size(48.dp))
                list.kind == SongList.Kind.Recent -> Icon(RemoteIcons.Queue, contentDescription = null, tint = Color.White, modifier = Modifier.size(48.dp))
                cover != null -> Image(cover.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                else -> Icon(RemoteIcons.Library, contentDescription = null, tint = Faint, modifier = Modifier.size(40.dp))
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(list.name, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(songCount(list.songs.size), color = Faint, fontSize = 12.sp)
    }
}

@Composable
private fun ListView(list: SongList, remote: Remote, onBack: () -> Unit) {
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundButton(RemoteIcons.Back, "Volver", onBack, size = 44.dp, iconSize = 24.dp)
            Spacer(Modifier.width(8.dp))
            Column(Modifier.weight(1f)) {
                Text(list.name, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(songCount(list.songs.size), color = Faint, fontSize = 12.sp)
            }
            PillButton("Reproducir", RemoteIcons.Play, filled = true) { remote.play(list.songs, 0, list.name) }
            Spacer(Modifier.width(8.dp))
            PillButton("Aleatorio", RemoteIcons.Shuffle) { remote.play(list.songs.shuffled(), 0, list.name) }
        }
        Spacer(Modifier.height(10.dp))
        LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            itemsIndexed(list.songs, key = { i, song -> "$i-${song.id}" }) { i, song ->
                SongRow(song, onClick = { remote.play(list.songs, i, list.name) }, trailing = { QueueButton(song, remote) })
            }
        }
    }
}

// adds a song to the end of the computer's queue, and says so for a moment
@Composable
private fun QueueButton(song: Song, remote: Remote) {
    var added by remember(song.id) { mutableStateOf(false) }
    LaunchedEffect(added) {
        if (added) {
            kotlinx.coroutines.delay(1_500)
            added = false
        }
    }
    RoundButton(
        if (added) RemoteIcons.Check else RemoteIcons.AddQueue,
        "Añadir a la cola",
        {
            remote.addToQueue(listOf(song))
            added = true
        },
        size = 40.dp, iconSize = 20.dp, tint = if (added) Color(0xFF6EE7A0) else Dim,
    )
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier) {
    Row(
        modifier.clip(CircleShape).background(Glass).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(RemoteIcons.Search, contentDescription = null, tint = Dim, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(10.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Buscar playlists o canciones", color = Faint, fontSize = 15.sp)
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                textStyle = TextStyle(color = Color.White, fontSize = 15.sp, fontFamily = Inter),
                cursorBrush = SolidColor(Color.White),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (value.isNotEmpty()) {
            Icon(
                RemoteIcons.Close, contentDescription = "Borrar búsqueda", tint = Dim,
                modifier = Modifier.size(20.dp).focusRing(CircleShape, 1.2f).clip(CircleShape).clickable { onChange("") },
            )
        }
    }
}

@Composable
private fun PillButton(label: String, icon: androidx.compose.ui.graphics.vector.ImageVector, filled: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier.focusRing(CircleShape).clip(CircleShape).background(if (filled) Color.White else Glass).clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = if (filled) Color.Black else Color.White, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(label, color = if (filled) Color.Black else Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

private fun songCount(n: Int) = if (n == 1) "1 canción" else "$n canciones"

// "canción" finds "Cancion" and "CANCIÓN"
private fun fold(text: String): String =
    Normalizer.normalize(text.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
