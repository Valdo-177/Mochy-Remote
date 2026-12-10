package com.valdo.mochyremote.link

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import kotlin.math.abs

// how the computer answered the last time it was asked
enum class Reach {
    // not asked yet since the remote opened
    Connecting,
    Ok,
    // no answer on the wi-fi: the computer is off, asleep, or moved to another address
    Offline,
    // the computer answered but Mochy's window isn't open there
    Closed,
    // "remote control" is switched off for this remote in the computer's device settings
    RemoteOff,
}

data class RemoteState(val pc: PairedPc?, val reach: Reach = Reach.Connecting, val now: NowPlaying? = null)

// the computer's library as the remote last fetched it
sealed interface LibraryState {
    data object Idle : LibraryState
    data object Loading : LibraryState
    data class Ready(val library: Library) : LibraryState
    data class Failed(val message: String) : LibraryState
}

// why pairing didn't go through, said in words people understand
class PairFailure(message: String) : Exception(message)

// the remote: who it's paired with, what that computer plays, and the buttons pressed here that go there
class Remote(private val context: Context, private val scope: CoroutineScope) {
    private val store = RemoteStore(context)

    private val _state = MutableStateFlow(RemoteState(store.pc))
    val state: StateFlow<RemoteState> = _state.asStateFlow()

    val openOnBoot get() = store.openOnBoot
    fun setOpenOnBoot(on: Boolean) {
        store.openOnBoot = on
    }

    private val _library = MutableStateFlow<LibraryState>(LibraryState.Idle)
    val library: StateFlow<LibraryState> = _library.asStateFlow()

    // a seek sent from here, held on screen until the computer's answers catch up with it
    private class SeekHold(val songId: String?, val until: Long)
    @Volatile private var seekHold: SeekHold? = null

    private var polling: Job? = null
    private var finding: Job? = null
    private val asking = Mutex()

    // the slider's newest spot only; a drag would otherwise be a request every frame
    private val wantedVolume = MutableSharedFlow<Float>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    init {
        scope.launch {
            wantedVolume.collect { volume ->
                command("volume", JSONObject().put("value", volume.toDouble()))
                delay(VolumeEveryMs)
            }
        }
    }

    // asks every second while the screen shows the remote, never while it's hidden
    fun resume() {
        if (polling?.isActive == true) return
        polling = scope.launch {
            while (isActive) {
                refresh()
                delay(PollMs)
            }
        }
    }

    fun pause() {
        polling?.cancel()
        polling = null
    }

    // pairing

    suspend fun pair(host: String, port: Int, code: String): Result<PairedPc> = withContext(Dispatchers.IO) {
        runCatching {
            val keyPair = LinkAuth.newKeyPair()
            val myId = store.deviceId
            val body = JSONObject()
                .put("code", code.trim())
                .put("phoneId", myId)
                .put("phoneName", store.deviceName)
                .put("kind", "phone")
                .put("userName", "")
                .put("hasAvatar", false)
                .put("avatar", "")
                // a port nothing listens on: the remote serves nothing, and the computer just finds it unreachable when it tries to sync
                .put("port", ListenNowherePort)
                .put("pub", LinkAuth.publicText(keyPair))
                .put("protocol", LinkServices.ProtocolVersion)
            val reply = try {
                LinkHttp.call("${LinkHttp.baseUrl(host, port)}/pair", null, body.toString())
            } catch (e: IOException) {
                throw PairFailure("No se pudo conectar con el PC. Revisa que esté en la misma Wi-Fi.")
            }
            when (reply.code) {
                200 -> Unit
                403 -> throw PairFailure("Código incorrecto. Revisa el que muestra Mochy en el PC.")
                409 -> throw PairFailure(
                    if (reply.body == "full") "El PC ya tiene 10 dispositivos vinculados." else "En el PC ya no está abierta la ventana de añadir dispositivo.",
                )
                426 -> throw PairFailure("Actualiza Mochy en el PC.")
                else -> throw PairFailure("El PC no aceptó la vinculación (${reply.code}).")
            }
            val json = JSONObject(reply.body)
            val pcId = json.optString("tvId").ifBlank { throw PairFailure("Respuesta extraña del PC.") }
            val otherPublic = json.optString("pub").ifBlank { throw PairFailure("Actualiza Mochy en el PC.") }
            val key = LinkAuth.sharedKey(keyPair, otherPublic, code, listOf(myId, pcId)) ?: throw PairFailure("No se pudo crear la clave.")
            val pc = PairedPc(
                id = pcId,
                name = json.optString("tvName").ifBlank { "PC" },
                host = host,
                port = json.optInt("port", 47_801),
                key = key,
            )
            store.pc = pc
            store.skewMs = 0
            _state.value = RemoteState(pc)
            pc
        }
    }

    // forgets the computer here; it keeps listing this remote until it's removed there too
    fun forget() {
        store.pc = null
        _state.value = RemoteState(null)
    }

    // buttons: each answers on screen at once, the computer's own answer follows a moment later

    fun toggle() {
        val now = System.currentTimeMillis()
        update { it.copy(playing = !it.playing, position = it.positionAt(now), readAt = now) }
        command("toggle")
    }

    fun next() {
        update { now -> now.upNext.firstOrNull()?.let { now.movedTo(it) } ?: now }
        command("next")
    }

    fun previous() = command("previous")

    fun seek(positionMs: Long) {
        val now = System.currentTimeMillis()
        update { it.copy(position = positionMs, readAt = now) }
        // the computer answers with where its player was a moment before the jump, and only says the new spot a few seconds
        // later, so until an answer agrees with the jump the bar stays where it was dragged to
        seekHold = SeekHold(_state.value.now?.song?.id, now + SeekHoldMs)
        command("seek", JSONObject().put("position", positionMs))
    }

    fun like(liked: Boolean) {
        update { it.copy(liked = liked) }
        command("like", JSONObject().put("value", liked))
    }

    fun shuffle(on: Boolean) {
        update { it.copy(shuffle = on) }
        command("shuffle", JSONObject().put("value", on))
    }

    fun repeat(on: Boolean) {
        update { it.copy(repeat = on) }
        command("repeat", JSONObject().put("value", if (on) 1 else 0))
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        update { it.copy(volume = clamped) }
        wantedVolume.tryEmit(clamped)
    }

    fun remove(index: Int) {
        update { now -> now.copy(upNext = now.upNext.filterNot { it.index == index }) }
        send("/remove", JSONObject().put("index", index))
    }

    // a list from the library plays on the computer from the song picked; a long one goes as a window around that song
    fun play(songs: List<Song>, index: Int, title: String? = null) {
        if (songs.isEmpty()) return
        val from = (index - MaxBefore).coerceAtLeast(0)
        val window = songs.subList(from, minOf(songs.size, from + MaxSent))
        val body = JSONObject()
            .put("songs", JSONArray().apply { window.forEach { put(it.toWire()) } })
            .put("index", index - from)
            .put("position", 0)
        title?.let { body.put("title", it) }
        send("/play", body)
    }

    // to the end of the computer's queue
    fun addToQueue(songs: List<Song>) {
        if (songs.isEmpty()) return
        send("/queue", JSONObject().put("songs", JSONArray().apply { songs.forEach { put(it.toWire()) } }))
    }

    // right after the song playing now
    fun playNext(songs: List<Song>) {
        if (songs.isEmpty()) return
        send("/next", JSONObject().put("songs", JSONArray().apply { songs.forEach { put(it.toWire()) } }))
    }

    fun loadLibrary(force: Boolean = false) {
        if (!force && (_library.value is LibraryState.Ready || _library.value is LibraryState.Loading)) return
        _library.value = LibraryState.Loading
        scope.launch {
            val pc = _state.value.pc ?: return@launch
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    // a big library takes the computer a moment to gather, so this one call waits longer
                    LinkHttp.call("${pc.base()}/library.json", LinkCredentials(store.deviceId, pc.key, store.skewMs), readTimeoutMs = 30_000)
                }
            }
            val reply = result.getOrNull()
            _library.value = when {
                reply == null -> LibraryState.Failed("No se pudo conectar con el PC.")
                reply.code == 403 -> LibraryState.Failed("En Mochy PC está desactivado compartir la biblioteca con este dispositivo (Settings › Device integration).")
                !reply.ok -> LibraryState.Failed("El PC no entregó la biblioteca (${reply.code}).")
                else -> runCatching { LibraryState.Ready(Library.fromJson(JSONObject(reply.body))) }
                    .getOrElse { LibraryState.Failed("La biblioteca llegó incompleta.") }
            }
        }
    }

    fun jump(index: Int) {
        update { now -> now.upNext.firstOrNull { it.index == index }?.let { now.movedTo(it) } ?: now }
        send("/jump", JSONObject().put("index", index))
    }

    private fun update(change: (NowPlaying) -> NowPlaying) {
        _state.update { state -> state.now?.let { state.copy(now = change(it)) } ?: state }
    }

    private fun command(action: String, extra: JSONObject = JSONObject()) = send("/control", extra.put("action", action))

    private fun send(path: String, body: JSONObject) {
        scope.launch {
            ask(path, body)
            refresh()
        }
    }

    // talking to the computer

    private suspend fun refresh() {
        val answer = ask("/now", null) ?: return
        val now = System.currentTimeMillis()
        var fresh = NowPlaying.fromJson(answer, now)
        seekHold?.let { hold ->
            val shown = _state.value.now
            when {
                now > hold.until || fresh.song?.id != hold.songId || shown == null -> seekHold = null
                // the computer caught up: its answer is trusted again from here on
                abs(fresh.positionAt(now) - shown.positionAt(now)) <= SeekAgreeMs -> seekHold = null
                else -> fresh = fresh.copy(position = shown.positionAt(now), readAt = now)
            }
        }
        _state.update { it.copy(now = fresh) }
    }

    // one signed call; null when it didn't go through, with the reason left in the state
    private suspend fun ask(path: String, body: JSONObject?): JSONObject? = withContext(Dispatchers.IO) {
        asking.withLock {
            val pc = _state.value.pc ?: return@withLock null
            // a clock found to be off is put right and the call tried once more straight away
            for (attempt in 0 until 2) {
                val reply = try {
                    LinkHttp.call("${pc.base()}$path", LinkCredentials(store.deviceId, pc.key, store.skewMs), body?.toString())
                } catch (e: IOException) {
                    reach(Reach.Offline)
                    findAgain(pc)
                    return@withLock null
                }
                when {
                    reply.ok -> {
                        reach(Reach.Ok)
                        return@withLock runCatching { JSONObject(reply.body.ifBlank { "{}" }) }.getOrDefault(JSONObject())
                    }
                    reply.code == 409 -> {
                        reach(Reach.Closed)
                        return@withLock null
                    }
                    reply.code == 403 -> {
                        reach(Reach.RemoteOff)
                        return@withLock null
                    }
                    reply.code == 401 -> {
                        val why = reply.header(LinkAuth.RefusedFor)
                        val there = reply.header(LinkAuth.RefusedAt)?.toLongOrNull()
                        if (why == "clock" && there != null) {
                            store.skewMs = there - System.currentTimeMillis()
                            continue
                        }
                        // only the computer itself saying it doesn't know this remote any more unpairs it
                        if (why == "unknown" && reply.header(LinkAuth.RefusedBy) == pc.id) {
                            forget()
                        }
                        return@withLock null
                    }
                    else -> return@withLock null
                }
            }
            null
        }
    }

    private fun reach(reach: Reach) {
        _state.update { if (it.reach == reach) it else it.copy(reach = reach) }
    }

    // the computer moved to another address (a new dhcp lease, another network card): found again by its id on the wi-fi
    private fun findAgain(pc: PairedPc) {
        if (finding?.isActive == true) return
        finding = scope.launch {
            val found = withTimeoutOrNull(FindForMs) {
                discoverPeers(context, LinkServices.Paired).first { list -> list.any { it.id == pc.id } }.first { it.id == pc.id }
            } ?: return@launch
            if (found.host == pc.host && found.port == pc.port) return@launch
            val moved = pc.copy(host = found.host, port = found.port)
            store.pc = moved
            _state.update { if (it.pc?.id == moved.id) it.copy(pc = moved) else it }
        }
    }

    private companion object {
        const val PollMs = 1_000L
        const val VolumeEveryMs = 120L
        const val FindForMs = 12_000L
        const val ListenNowherePort = 47_809
        const val MaxSent = 300
        const val MaxBefore = 50
        // past this the computer has surely sent where it really is, even while paused when it only reports every 30 s
        const val SeekHoldMs = 35_000L
        const val SeekAgreeMs = 2_500L
    }
}

// the computer moved on to one of its queued songs, so what played before it drops off the front
private fun NowPlaying.movedTo(item: QueueItem): NowPlaying = copy(
    song = item.song,
    index = item.index,
    upNext = upNext.dropWhile { it.index != item.index }.drop(1),
    position = 0L,
    duration = item.song.duration * 1000L,
    liked = false,
    readAt = System.currentTimeMillis(),
)
