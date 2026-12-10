package com.valdo.mochyremote.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.valdo.mochyremote.link.Lyrics
import com.valdo.mochyremote.link.LyricsSource
import com.valdo.mochyremote.link.NowPlaying
import com.valdo.mochyremote.link.Remote
import com.valdo.mochyremote.link.Song

// lyrics

@Composable
fun LyricsPane(now: NowPlaying?, remote: Remote) {
    val song = now?.song
    var lyrics by remember(song?.id) { mutableStateOf<Lyrics?>(null) }
    var looking by remember(song?.id) { mutableStateOf(true) }
    LaunchedEffect(song?.id) {
        lyrics = song?.let { LyricsSource.find(it) }
        looking = false
    }

    when {
        song == null -> Message("Nada sonando en el PC")
        looking -> Loading("Buscando la letra…")
        lyrics == null -> Message("No encontramos la letra de esta canción")
        else -> LyricsLines(lyrics!!, now, remote)
    }
}

@Composable
private fun LyricsLines(lyrics: Lyrics, now: NowPlaying?, remote: Remote) {
    // a hair early, so a line lights up as it starts being sung rather than just after
    val position = rememberPosition(now, everyMs = 150) + 250
    val current = lyrics.lineAt(position)
    val list = rememberLazyListState()
    val density = LocalDensity.current

    // the sung line slides to about a third of the way down, unless a finger is scrolling the words
    LaunchedEffect(current) {
        if (current >= 0 && !list.isScrollInProgress) {
            // the line before stays in sight above the one being sung
            val offset = with(density) { -64.dp.roundToPx() }
            list.animateScrollToItem(current, offset)
        }
    }

    LazyColumn(
        state = list,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(top = 8.dp, bottom = 260.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        itemsIndexed(lyrics.lines) { index, line ->
            val sung = !lyrics.synced || index == current
            val passed = lyrics.synced && index < current
            val color by animateColorAsState(
                when {
                    sung -> Color.White
                    passed -> Color.White.copy(alpha = 0.45f)
                    else -> Color.White.copy(alpha = 0.28f)
                },
                tween(300), label = "line",
            )
            val scale by animateFloatAsState(if (lyrics.synced && index == current) 1f else 0.94f, tween(300), label = "scale")
            Text(
                text = line.text.ifBlank { "♪" },
                color = color,
                fontSize = if (lyrics.synced) 27.sp else 22.sp,
                lineHeight = if (lyrics.synced) 33.sp else 29.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth()
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 0.5f)
                    }
                    .focusRing(RoundedCornerShape(10.dp), 1f)
                    .clip(RoundedCornerShape(10.dp))
                    // a tapped line jumps the song to it
                    .clickable(enabled = lyrics.synced) { remote.seek(line.atMs) }
                    .padding(vertical = 4.dp, horizontal = 6.dp),
            )
        }
        item {
            Text("Letra de LRCLIB", color = Faint, fontSize = 12.sp, modifier = Modifier.padding(start = 6.dp, top = 24.dp))
        }
    }
}

// queue

@Composable
fun QueuePane(now: NowPlaying?, remote: Remote, enabled: Boolean) {
    val song = now?.song
    if (song == null) {
        Message("La cola está vacía")
        return
    }
    LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(4.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
        item { SectionTitle("Sonando ahora") }
        item { SongRow(song, highlighted = true) }
        if (now.upNext.isNotEmpty()) {
            item { SectionTitle("A continuación", top = 14.dp) }
            itemsIndexed(now.upNext, key = { _, item -> "${item.index}-${item.song.id}" }) { _, item ->
                SongRow(
                    item.song,
                    onClick = if (enabled) ({ remote.jump(item.index) }) else null,
                    trailing = {
                        RoundButton(RemoteIcons.Close, "Quitar de la cola", { remote.remove(item.index) }, size = 40.dp, iconSize = 20.dp, tint = Dim, enabled = enabled)
                    },
                )
            }
            item {
                Text(
                    "Mochy PC comparte las próximas ${now.upNext.size} canciones de su cola.",
                    color = Faint, fontSize = 12.sp, modifier = Modifier.padding(start = 8.dp, top = 12.dp),
                )
            }
        } else {
            item { Text("No hay más canciones en la cola.", color = Dim, fontSize = 14.sp, modifier = Modifier.padding(8.dp)) }
        }
    }
}

// shared bits

@Composable
fun SongRow(
    song: Song,
    highlighted: Boolean = false,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val cover = rememberCover(song.thumbnail, px = 120)
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.focusRing(RoundedCornerShape(14.dp), 1.02f) else Modifier).clip(RoundedCornerShape(14.dp))
            .background(if (highlighted) GlassStrong else Color.Transparent)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(46.dp).clip(RoundedCornerShape(8.dp)).background(Glass), contentAlignment = Alignment.Center) {
            if (cover != null) {
                Image(cover.image, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Icon(RemoteIcons.Note, contentDescription = null, tint = Faint, modifier = Modifier.size(20.dp))
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(song.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(song.artists, color = Dim, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (song.duration > 0) {
            Text(formatTime(song.duration * 1000L), color = Faint, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 8.dp))
        }
        trailing?.invoke()
    }
}

@Composable
fun SectionTitle(text: String, top: androidx.compose.ui.unit.Dp = 0.dp) {
    Text(
        text, color = Faint, fontSize = 12.sp, fontWeight = FontWeight.Bold,
        modifier = Modifier.padding(start = 8.dp, top = top, bottom = 4.dp),
    )
}

@Composable
fun Message(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, color = Dim, fontSize = 16.sp)
    }
}

@Composable
fun Loading(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(color = Dim, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(12.dp))
            Text(text, color = Dim, fontSize = 15.sp)
        }
    }
}
