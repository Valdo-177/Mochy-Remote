package com.valdo.mochyremote.ui

import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.valdo.mochyremote.link.NowPlaying
import com.valdo.mochyremote.link.Reach
import com.valdo.mochyremote.link.Remote
import com.valdo.mochyremote.link.RemoteState
import kotlinx.coroutines.delay

@Composable
fun PlayerScreen(remote: Remote, state: RemoteState) {
    val now = state.now
    val song = now?.song
    val cover = rememberCover(song?.thumbnail)
    val tint by animateColorAsState(cover?.tint ?: Color(0xFF2A2A2A), tween(900), label = "tint")
    var showSettings by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        // the cover, blown up and blurred behind everything, the way Mochy's own player backs itself
        if (cover != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            Image(
                bitmap = cover.image,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize().blur(60.dp),
                alpha = 0.45f,
            )
        }
        Box(
            Modifier.fillMaxSize().background(
                Brush.linearGradient(listOf(tint.copy(alpha = 0.75f), Color.Black.copy(alpha = 0.55f), Color.Black.copy(alpha = 0.9f))),
            ),
        )

        Row(
            Modifier.fillMaxSize().padding(horizontal = 32.dp, vertical = 24.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CoverArt(cover?.image, Modifier.fillMaxHeight().aspectRatio(1f))
            Spacer(Modifier.width(36.dp))
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.SpaceBetween) {
                TopBar(state, onSettings = { showSettings = true })
                SongText(state)
                SeekBar(now, onSeek = remote::seek)
                Transport(now, remote, enabled = state.reach == Reach.Ok && song != null)
                BottomRow(now, remote, enabled = state.reach == Reach.Ok && song != null)
            }
        }
    }

    if (showSettings) SettingsDialog(remote, state, onClose = { showSettings = false })
}

@Composable
private fun CoverArt(image: androidx.compose.ui.graphics.ImageBitmap?, modifier: Modifier) {
    val shape = RoundedCornerShape(22.dp)
    Box(modifier.shadow(24.dp, shape).clip(shape).background(Glass), contentAlignment = Alignment.Center) {
        AnimatedContent(image, transitionSpec = { fadeIn(tween(400)) togetherWith fadeOut(tween(400)) }, label = "cover") { shown ->
            if (shown != null) {
                Image(shown, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(RemoteIcons.Note, contentDescription = null, tint = Faint, modifier = Modifier.size(72.dp))
                }
            }
        }
    }
}

@Composable
private fun TopBar(state: RemoteState, onSettings: () -> Unit) {
    val (dot, label) = when (state.reach) {
        Reach.Ok -> Color(0xFF6EE7A0) to (state.pc?.name ?: "PC")
        Reach.Connecting -> Color(0xFFFFD166) to "Conectando con ${state.pc?.name ?: "el PC"}…"
        Reach.Offline -> Color(0xFFFF8A80) to "Buscando ${state.pc?.name ?: "el PC"}…"
        Reach.Closed -> Color(0xFFFFD166) to "Abre Mochy en ${state.pc?.name ?: "el PC"}"
        Reach.RemoteOff -> Color(0xFFFF8A80) to "Activa el control remoto en Mochy PC"
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.clip(CircleShape).background(Glass).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).clip(CircleShape).background(dot))
            Spacer(Modifier.width(10.dp))
            Icon(RemoteIcons.Computer, contentDescription = null, tint = Dim, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.weight(1f))
        RoundButton(RemoteIcons.Settings, "Ajustes", onSettings, size = 40.dp, iconSize = 22.dp, tint = Dim)
    }
}

@Composable
private fun SongText(state: RemoteState) {
    val song = state.now?.song
    Column {
        AnimatedContent(song?.id, transitionSpec = { fadeIn(tween(300)) togetherWith fadeOut(tween(200)) }, label = "song") { _ ->
            Column {
                Text(
                    text = song?.title ?: if (state.reach == Reach.Ok) "Nada sonando en el PC" else "Mochy Remote",
                    color = Color.White,
                    fontSize = TitleSize,
                    lineHeight = 34.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = listOfNotNull(song?.artists?.takeIf { it.isNotBlank() }, song?.album).joinToString(" · ")
                        .ifBlank { if (song == null) "Elige una canción en Mochy" else "" },
                    color = Dim,
                    fontSize = 18.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun SeekBar(now: NowPlaying?, onSeek: (Long) -> Unit) {
    // a clock that ticks while the song plays, so the bar moves between the computer's answers
    var clock by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(now?.playing, now?.readAt) {
        while (now?.playing == true) {
            clock = System.currentTimeMillis()
            delay(250)
        }
        clock = System.currentTimeMillis()
    }
    val duration = now?.duration ?: 0L
    val position = now?.positionAt(clock) ?: 0L
    var dragging by remember { mutableStateOf(false) }
    var dragValue by remember { mutableFloatStateOf(0f) }
    val fraction = if (dragging) dragValue else if (duration > 0) (position.toFloat() / duration).coerceIn(0f, 1f) else 0f

    Column {
        Slider(
            value = fraction,
            onValueChange = {
                dragging = true
                dragValue = it
            },
            onValueChangeFinished = {
                if (duration > 0) onSeek((dragValue * duration).toLong())
                dragging = false
            },
            enabled = duration > 0,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = GlassStrong,
                disabledThumbColor = Faint,
                disabledActiveTrackColor = Faint,
                disabledInactiveTrackColor = Glass,
            ),
            modifier = Modifier.fillMaxWidth().height(32.dp),
        )
        Row(Modifier.fillMaxWidth()) {
            val shown = if (dragging) (dragValue * duration).toLong() else position
            Text(formatTime(shown), color = Dim, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.weight(1f))
            Text(if (duration > 0) "-" + formatTime(duration - shown) else "--:--", color = Dim, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun Transport(now: NowPlaying?, remote: Remote, enabled: Boolean) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
        RoundButton(
            RemoteIcons.Shuffle, "Aleatorio", { remote.shuffle(!(now?.shuffle ?: false)) },
            size = 48.dp, iconSize = 24.dp, enabled = enabled,
            tint = if (now?.shuffle == true) Color.White else Faint,
            background = if (now?.shuffle == true) Glass else Color.Transparent,
        )
        RoundButton(RemoteIcons.Previous, "Anterior", remote::previous, size = 64.dp, iconSize = 36.dp, enabled = enabled)
        RoundButton(
            if (now?.playing == true) RemoteIcons.Pause else RemoteIcons.Play,
            if (now?.playing == true) "Pausar" else "Reproducir",
            remote::toggle,
            size = 84.dp, iconSize = 42.dp, enabled = enabled,
            background = Color.White, tint = Color.Black,
        )
        RoundButton(RemoteIcons.Next, "Siguiente", remote::next, size = 64.dp, iconSize = 36.dp, enabled = enabled)
        RoundButton(
            RemoteIcons.RepeatOne, "Repetir", { remote.repeat(!(now?.repeat ?: false)) },
            size = 48.dp, iconSize = 24.dp, enabled = enabled,
            tint = if (now?.repeat == true) Color.White else Faint,
            background = if (now?.repeat == true) Glass else Color.Transparent,
        )
    }
}

@Composable
private fun BottomRow(now: NowPlaying?, remote: Remote, enabled: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val liked = now?.liked == true
        RoundButton(
            if (liked) RemoteIcons.Heart else RemoteIcons.HeartOutline,
            if (liked) "Quitar me gusta" else "Me gusta",
            { remote.like(!liked) },
            size = 48.dp, iconSize = 26.dp, enabled = enabled,
            tint = if (liked) Color(0xFFFF5C8A) else Color.White,
        )
        Spacer(Modifier.width(12.dp))
        val volume = now?.volume
        if (volume != null) {
            Icon(RemoteIcons.VolumeLow, contentDescription = null, tint = Dim, modifier = Modifier.size(20.dp))
            var dragging by remember { mutableStateOf<Float?>(null) }
            Slider(
                value = dragging ?: volume,
                onValueChange = {
                    dragging = it
                    remote.setVolume(it)
                },
                onValueChangeFinished = { dragging = null },
                colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Dim, inactiveTrackColor = Glass),
                modifier = Modifier.widthIn(max = 220.dp).weight(1f).height(32.dp).padding(horizontal = 6.dp),
            )
            Icon(RemoteIcons.Volume, contentDescription = null, tint = Dim, modifier = Modifier.size(20.dp))
        } else {
            Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.width(16.dp))
        // what plays next, tapped to jump straight to it
        val next = now?.upNext?.firstOrNull()
        Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
            if (next != null) {
                Row(
                    Modifier.clip(RoundedCornerShape(14.dp)).background(Glass).clickable(enabled = enabled) { remote.jump(next.index) }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Text("A continuación", color = Faint, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                        Text(next.song.title, color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsDialog(remote: Remote, state: RemoteState, onClose: () -> Unit) {
    var openOnBoot by remember { mutableStateOf(remote.openOnBoot) }
    var confirmForget by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Color(0xFF161616),
        title = { Text("Ajustes", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Abrir al encender el teléfono", color = Color.White, fontWeight = FontWeight.Medium)
                        Text("Mochy Remote se abre solo cuando el teléfono termina de arrancar", color = Dim, fontSize = 13.sp)
                    }
                    Switch(
                        checked = openOnBoot,
                        onCheckedChange = {
                            openOnBoot = it
                            remote.setOpenOnBoot(it)
                        },
                        colors = SwitchDefaults.colors(checkedTrackColor = Color.White, checkedThumbColor = Color.Black),
                    )
                }
                Spacer(Modifier.height(20.dp))
                Text("Vinculado con ${state.pc?.name ?: "—"}", color = Dim, fontSize = 13.sp)
                Text("${state.pc?.host}:${state.pc?.port}", color = Faint, fontSize = 12.sp)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Listo", color = Color.White) } },
        dismissButton = {
            TextButton(onClick = {
                if (confirmForget) {
                    remote.forget()
                    onClose()
                } else {
                    confirmForget = true
                }
            }) { Text(if (confirmForget) "Toca otra vez para desvincular" else "Desvincular", color = Color(0xFFFF8A80)) }
        },
    )
}
