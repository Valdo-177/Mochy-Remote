package com.valdo.mochyremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.valdo.mochyremote.link.PairedPc
import com.valdo.mochyremote.link.PcLive
import com.valdo.mochyremote.link.Reach
import com.valdo.mochyremote.link.Remote
import com.valdo.mochyremote.link.RemoteState

val OkGreen = Color(0xFF6EE7A0)
val WaitYellow = Color(0xFFFFD166)
val ErrorRed = Color(0xFFFF8A80)
val JamPurple = Color(0xFFB69CFF)

// a computer's state in a few words, with the colour of its dot
fun describe(live: PcLive?): Pair<Color, String> = when (live?.reach ?: Reach.Connecting) {
    Reach.Ok -> {
        val song = live?.now?.song
        when {
            song != null && live?.now?.playing == true -> OkGreen to "Sonando: ${song.title}"
            song != null -> OkGreen to "En pausa: ${song.title}"
            else -> OkGreen to "Mochy abierto"
        }
    }
    Reach.Connecting -> WaitYellow to "Conectando…"
    Reach.Closed -> WaitYellow to "Mochy cerrado"
    Reach.Offline -> ErrorRed to "Apagado o fuera de la Wi-Fi"
    Reach.RemoteOff -> ErrorRed to "Control remoto desactivado en el PC"
}

// every paired computer: which one is steered, how each one is, who's in the jam, and adding one more
@Composable
fun ComputersDialog(remote: Remote, state: RemoteState, onClose: () -> Unit) {
    var forgetting by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onClose,
        // wide enough for a computer's name and what it plays, on a phone lying on its side
        properties = DialogProperties(usePlatformDefaultWidth = false),
        modifier = Modifier.widthIn(max = 640.dp).fillMaxWidth(0.72f),
        containerColor = Color(0xFF161616),
        title = { Text("Tus PCs", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                LazyColumn(Modifier.heightIn(max = 230.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.pcs, key = { it.id }) { pc ->
                        ComputerRow(
                            pc = pc,
                            live = state.live[pc.id],
                            active = pc.id == state.activeId,
                            inJam = pc.id in state.jam,
                            forgetting = forgetting == pc.id,
                            onSelect = {
                                remote.select(pc.id)
                                onClose()
                            },
                            onJam = { remote.setInJam(pc.id, it) },
                            onForget = {
                                if (forgetting == pc.id) {
                                    remote.forget(pc.id)
                                    forgetting = null
                                } else {
                                    forgetting = pc.id
                                }
                            },
                        )
                    }
                }
                Spacer(Modifier.size(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Seguir la música", color = Color.White, fontWeight = FontWeight.Medium, fontSize = 15.sp)
                        Text(
                            "Si pones música en otro PC, o el actual se apaga o cierras Mochy, el remote se cambia solo",
                            color = Dim, fontSize = 12.sp, lineHeight = 16.sp,
                        )
                    }
                    Switch(
                        checked = state.autoSwitch,
                        onCheckedChange = remote::setAutoSwitch,
                        colors = SwitchDefaults.colors(checkedTrackColor = Color.White, checkedThumbColor = Color.Black),
                    )
                }
                if (state.jam.isNotEmpty()) {
                    Spacer(Modifier.size(6.dp))
                    Text(
                        "En una jam los botones van a todos los PCs marcados, y el remote no se cambia solo.",
                        color = JamPurple, fontSize = 12.sp, lineHeight = 16.sp,
                    )
                }
            }
        },
        confirmButton = {
            Row {
                if (state.jam.isNotEmpty()) {
                    TextButton(modifier = Modifier.focusRing(CircleShape, 1.04f), onClick = remote::syncJam) { Text("Sincronizar jam", color = JamPurple) }
                }
                TextButton(modifier = Modifier.focusRing(CircleShape, 1.04f), onClick = {
                    remote.startAdding()
                    onClose()
                }) { Text("+ Vincular otro PC", color = Color.White, fontWeight = FontWeight.SemiBold) }
            }
        },
        dismissButton = { TextButton(modifier = Modifier.focusRing(CircleShape, 1.04f), onClick = onClose) { Text("Cerrar", color = Dim) } },
    )
}

@Composable
private fun ComputerRow(
    pc: PairedPc,
    live: PcLive?,
    active: Boolean,
    inJam: Boolean,
    forgetting: Boolean,
    onSelect: () -> Unit,
    onJam: (Boolean) -> Unit,
    onForget: () -> Unit,
) {
    val (dot, status) = describe(live)
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().focusRing(shape, 1.02f).clip(shape)
            .background(if (active) GlassStrong else Glass)
            .border(if (active) 1.5.dp else 0.dp, if (active) Color.White.copy(alpha = 0.7f) else Color.Transparent, shape)
            .clickable(onClick = onSelect)
            .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(9.dp).clip(CircleShape).background(dot))
        Spacer(Modifier.width(12.dp))
        Icon(RemoteIcons.Computer, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(pc.name, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(status, color = Dim, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        if (active) {
            Chip("Controlando", Color.White, Color.Black)
        } else {
            Chip(
                if (inJam) "En la jam" else "Jam",
                if (inJam) JamPurple else Color.Transparent,
                if (inJam) Color.Black else Dim,
                border = !inJam,
                onClick = { onJam(!inJam) },
            )
        }
        Spacer(Modifier.width(4.dp))
        if (forgetting) {
            TextButton(modifier = Modifier.focusRing(CircleShape, 1.04f), onClick = onForget) { Text("Olvidar", color = ErrorRed, fontSize = 13.sp) }
        } else {
            RoundButton(RemoteIcons.Close, "Olvidar ${pc.name}", onForget, size = 36.dp, iconSize = 18.dp, tint = Faint)
        }
    }
}

@Composable
private fun Chip(text: String, background: Color, color: Color, border: Boolean = false, onClick: (() -> Unit)? = null) {
    Text(
        text,
        color = color,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        modifier = Modifier.then(if (onClick != null) Modifier.focusRing(CircleShape, 1.1f) else Modifier).clip(CircleShape).background(background)
            .border(if (border) 1.dp else 0.dp, if (border) Faint else Color.Transparent, CircleShape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 11.dp, vertical = 6.dp),
    )
}
