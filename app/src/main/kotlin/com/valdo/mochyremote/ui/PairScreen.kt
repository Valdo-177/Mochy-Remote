package com.valdo.mochyremote.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.valdo.mochyremote.link.LinkPeer
import com.valdo.mochyremote.link.LinkServices
import com.valdo.mochyremote.link.Remote
import com.valdo.mochyremote.link.discoverPeers
import kotlinx.coroutines.launch

private const val CodeLength = 6

// pairing, laid out for a phone on its side: the computers showing their "add device" screen on the left, a keypad for the code on the right
@Composable
fun PairScreen(remote: Remote, onCancel: (() -> Unit)? = null) {
    val context = LocalContext.current
    val peers by remember { discoverPeers(context, LinkServices.Pairing) }.collectAsState(initial = emptyList())
    // a phone or a tv showing a code can't be steered from here, only Mochy on a computer
    val computers = peers.filter { it.kind == "desktop" || it.kind.isBlank() }
    var picked by remember { mutableStateOf<LinkPeer?>(null) }
    var typedAddress by remember { mutableStateOf<String?>(null) }
    var askAddress by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    // android's back gesture calls off adding one more computer, like the arrow
    if (onCancel != null) androidx.activity.compose.BackHandler(onBack = onCancel)

    // the only computer around is picked without asking
    LaunchedEffect(computers) {
        if (picked == null && typedAddress == null && computers.size == 1) picked = computers.first()
        if (picked != null && computers.none { it.id == picked?.id }) picked = computers.firstOrNull()
    }

    fun submit() {
        val target = typedAddress?.let { address ->
            val host = address.substringBefore(':').trim()
            val port = address.substringAfter(':', "").trim().toIntOrNull() ?: LinkServices.PairPort
            host to port
        } ?: picked?.let { it.host to it.port } ?: run {
            error = "Primero elige tu PC a la izquierda."
            return
        }
        busy = true
        error = null
        scope.launch {
            remote.pair(target.first, target.second, code).onFailure {
                error = it.message ?: "No se pudo vincular."
                code = ""
            }
            busy = false
        }
    }

    Box(
        Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF1E1E1E), Color.Black, Color.Black))),
    ) {
        Row(Modifier.fillMaxSize().padding(horizontal = 36.dp, vertical = 24.dp)) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onCancel != null) {
                        RoundButton(RemoteIcons.Back, "Volver", onCancel, size = 44.dp, iconSize = 24.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text(if (onCancel != null) "Vincular otro PC" else "Mochy Remote", color = Color.White, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "En Mochy para PC abre Settings › Device integration › Add device. Tu PC aparecerá aquí; escribe el código que muestra.",
                    color = Dim, fontSize = 15.sp, lineHeight = 21.sp,
                )
                Spacer(Modifier.height(18.dp))
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(computers, key = { it.id }) { peer ->
                        PeerCard(
                            name = peer.name,
                            detail = peer.host,
                            selected = typedAddress == null && picked?.id == peer.id,
                            onClick = {
                                picked = peer
                                typedAddress = null
                                error = null
                            },
                        )
                    }
                    if (typedAddress != null) {
                        item(key = "typed") { PeerCard(name = "PC por dirección", detail = typedAddress.orEmpty(), selected = true, onClick = { askAddress = true }) }
                    }
                    if (computers.isEmpty() && typedAddress == null) {
                        item(key = "looking") {
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 8.dp)) {
                                CircularProgressIndicator(color = Dim, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(12.dp))
                                Text("Buscando PCs en la Wi-Fi…", color = Dim, fontSize = 15.sp)
                            }
                        }
                    }
                }
                TextButton(modifier = Modifier.focusRing(CircleShape, 1.04f), onClick = { askAddress = true }) {
                    Text("¿No aparece? Escribir la dirección del PC", color = Dim, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.width(36.dp))
            Column(Modifier.width(330.dp).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                CodeBoxes(code)
                Spacer(Modifier.height(8.dp))
                Box(Modifier.height(22.dp), contentAlignment = Alignment.Center) {
                    when {
                        busy -> CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        error != null -> Text(error.orEmpty(), color = Color(0xFFFF8A80), fontSize = 13.sp, textAlign = TextAlign.Center, maxLines = 1)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Keypad(
                    enabled = !busy,
                    canSubmit = code.length == CodeLength,
                    onDigit = { if (code.length < CodeLength) code += it; error = null },
                    onBack = { code = code.dropLast(1) },
                    onSubmit = ::submit,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }

    if (askAddress) {
        AddressDialog(
            initial = typedAddress.orEmpty(),
            onDone = { address ->
                askAddress = false
                if (address.isNotBlank()) {
                    typedAddress = address.trim()
                    picked = null
                    error = null
                }
            },
        )
    }
}

@Composable
private fun PeerCard(name: String, detail: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(
        Modifier.fillMaxWidth().focusRing(shape, 1.02f).clip(shape)
            .background(if (selected) GlassStrong else Glass)
            .border(if (selected) 1.5.dp else 0.dp, if (selected) Color.White.copy(alpha = 0.7f) else Color.Transparent, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(RemoteIcons.Computer, contentDescription = null, tint = Color.White, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(14.dp))
        Column {
            Text(name, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, color = Faint, fontSize = 13.sp)
        }
    }
}

@Composable
private fun CodeBoxes(code: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(CodeLength) { i ->
            val filled = i < code.length
            Box(
                Modifier.size(width = 44.dp, height = 54.dp).clip(RoundedCornerShape(12.dp))
                    .background(if (filled) GlassStrong else Glass)
                    .border(1.dp, if (i == code.length) Color.White.copy(alpha = 0.6f) else Color.Transparent, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(code.getOrNull(i)?.toString().orEmpty(), color = Color.White, fontSize = 26.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun Keypad(enabled: Boolean, canSubmit: Boolean, onDigit: (String) -> Unit, onBack: () -> Unit, onSubmit: () -> Unit, modifier: Modifier) {
    val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "✓"))
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        rows.forEach { row ->
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { key ->
                    val isSubmit = key == "✓"
                    val active = enabled && (!isSubmit || canSubmit)
                    Box(
                        Modifier.weight(1f).fillMaxHeight().focusRing(RoundedCornerShape(14.dp)).clip(RoundedCornerShape(14.dp))
                            .background(if (isSubmit && canSubmit) Color.White else Glass)
                            .clickable(enabled = active) {
                                when (key) {
                                    "⌫" -> onBack()
                                    "✓" -> onSubmit()
                                    else -> onDigit(key)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        when (key) {
                            "⌫" -> Icon(RemoteIcons.Backspace, contentDescription = "Borrar", tint = Color.White, modifier = Modifier.size(22.dp))
                            "✓" -> Text("Vincular", color = if (canSubmit) Color.Black else Faint, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                            else -> Text(key, color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddressDialog(initial: String, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = { onDone("") },
        containerColor = Color(0xFF161616),
        title = { Text("Dirección del PC", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text("La que muestra Mochy en la ventana de añadir dispositivo, por ejemplo 192.168.1.20", color = Dim, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    singleLine = true,
                    placeholder = { Text("192.168.1.20") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = Color.White, cursorColor = Color.White),
                )
            }
        },
        confirmButton = { TextButton(modifier = Modifier.focusRing(CircleShape, 1.04f), onClick = { onDone(text) }) { Text("Usar", color = Color.White) } },
        dismissButton = { TextButton(modifier = Modifier.focusRing(CircleShape, 1.04f), onClick = { onDone("") }) { Text("Cancelar", color = Dim) } },
    )
}
