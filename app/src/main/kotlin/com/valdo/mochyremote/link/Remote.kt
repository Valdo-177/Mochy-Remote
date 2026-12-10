package com.valdo.mochyremote.link

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.coroutineScope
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
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

// how a computer answered the last time it was asked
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

// what one paired computer last said
data class PcLive(val reach: Reach = Reach.Connecting, val now: NowPlaying? = null, val playingSince: Long = 0L) {
    val playing get() = reach == Reach.Ok && now?.playing == true
}

data class RemoteState(
    val pcs: List<PairedPc> = emptyList(),
    // the computer the screen shows and the buttons go to
    val activeId: String? = null,
    val live: Map<String, PcLive> = emptyMap(),
    // computers that take the buttons together with the active one
    val jam: Set<String> = emptySet(),
    val autoSwitch: Boolean = true,
    // the pairing screen is open to add one more computer
    val adding: Boolean = false,
    // a line shown for a moment, "now on Oficina"
    val notice: String? = null,
) {
    val pc: PairedPc? get() = pcs.firstOrNull { it.id == activeId }
    val reach: Reach get() = live[activeId]?.reach ?: Reach.Connecting
    val now: NowPlaying? get() = live[activeId]?.now
    // the jam's other members, the active one left out
    val jamOthers: List<PairedPc> get() = pcs.filter { it.id != activeId && it.id in jam }
}

// the active computer's library as the remote last fetched it
sealed interface LibraryState {
    data object Idle : LibraryState
    data object Loading : LibraryState
    data class Ready(val library: Library) : LibraryState
    data class Failed(val message: String) : LibraryState
}

// why pairing didn't go through, said in words people understand
class PairFailure(message: String) : Exception(message)

// the remote: the computers it's paired with, what each plays, and the buttons pressed here that go to one or to a jam
class Remote(private val context: Context, private val scope: CoroutineScope) {
    private val store = RemoteStore(context)

    private val _state = MutableStateFlow(
        store.pcs.let { pcs ->
            RemoteState(
                pcs = pcs,
                activeId = store.activeId?.takeIf { id -> pcs.any { it.id == id } } ?: pcs.firstOrNull()?.id,
                jam = store.jam.filter { id -> pcs.any { it.id == id } }.toSet(),
                autoSwitch = store.autoSwitch,
            )
        },
    )
    val state: StateFlow<RemoteState> = _state.asStateFlow()

    private val _library = MutableStateFlow<LibraryState>(LibraryState.Idle)
    val library: StateFlow<LibraryState> = _library.asStateFlow()

    val openOnBoot get() = store.openOnBoot
    fun setOpenOnBoot(on: Boolean) {
        store.openOnBoot = on
    }

    // a seek sent from here, held on screen until the computer's answers catch up with it
    private class SeekHold(val pcId: String, val songId: String?, val until: Long)
    @Volatile private var seekHold: SeekHold? = null

    private var polling: Job? = null
    private var noticeJob: Job? = null
    private val finding = ConcurrentHashMap<String, Job>()
    // one call at a time per computer, so a slow one never holds up the others
    private val asking = ConcurrentHashMap<String, Mutex>()

    // the slider's newest spot only; a drag would otherwise be a request every frame
    private val wantedVolume = MutableSharedFlow<Float>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    init {
        scope.launch {
            wantedVolume.collect { volume ->
                command("volume", JSONObject().put("value", volume.toDouble()), toJam = false)
                delay(VolumeEveryMs)
            }
        }
    }

    // asks every second while the screen shows the remote, never while it's hidden; the other computers less often,
    // enough to show how they are and to notice when music starts on one of them
    fun resume() {
        if (polling?.isActive == true) return
        polling = scope.launch {
            var round = 0
            while (isActive) {
                val state = _state.value
                coroutineScope {
                    state.pcs.forEach { pc ->
                        val often = pc.id == state.activeId || pc.id in state.jam
                        if (often || round % OthersEvery == 0) launch { refresh(pc.id) }
                    }
                }
                followMusic()
                round++
                delay(PollMs)
            }
        }
    }

    fun pause() {
        polling?.cancel()
        polling = null
    }

    // choosing and adding computers

    fun select(id: String, said: Boolean = false) {
        if (_state.value.pcs.none { it.id == id }) return
        store.activeId = id
        _state.update { it.copy(activeId = id, jam = it.jam - id) }
        store.jam = _state.value.jam
        _library.value = LibraryState.Idle
        seekHold = null
        if (said) notice("Ahora controlas ${_state.value.pc?.name}")
        scope.launch { refresh(id) }
    }

    fun setAutoSwitch(on: Boolean) {
        store.autoSwitch = on
        _state.update { it.copy(autoSwitch = on) }
    }

    fun startAdding() = _state.update { it.copy(adding = true) }
    fun stopAdding() = _state.update { it.copy(adding = false) }

    // forgets a computer here; it keeps listing this remote until it's removed there too
    fun forget(id: String) {
        val pcs = _state.value.pcs.filterNot { it.id == id }
        store.pcs = pcs
        _state.update { state ->
            val active = if (state.activeId == id) pcs.firstOrNull()?.id else state.activeId
            state.copy(pcs = pcs, activeId = active, live = state.live - id, jam = state.jam - id)
        }
        store.activeId = _state.value.activeId
        store.jam = _state.value.jam
        _library.value = LibraryState.Idle
    }

    // jam

    // a computer joining starts on what the active one plays, at the same spot
    fun setInJam(id: String, on: Boolean) {
        if (id == _state.value.activeId) return
        _state.update { it.copy(jam = if (on) it.jam + id else it.jam - id) }
        store.jam = _state.value.jam
        if (on) {
            _state.value.pcs.firstOrNull { it.id == id }?.let { joining -> scope.launch { catchUp(listOf(joining)) } }
        }
    }

    // every computer in the jam plays the active one's song and queue from where it is now
    fun syncJam() {
        val others = _state.value.jamOthers
        if (others.isNotEmpty()) scope.launch { catchUp(others) }
    }

    private suspend fun catchUp(targets: List<PairedPc>) {
        val now = _state.value.now ?: return
        val song = now.song ?: return
        val songs = listOf(song) + now.upNext.map { it.song }
        val at = System.currentTimeMillis()
        targets.forEach { pc ->
            // the moment it takes to get there is added, so they start as close together as the wi-fi allows
            val body = JSONObject()
                .put("songs", JSONArray().apply { songs.forEach { put(it.toWire()) } })
                .put("index", 0)
                .put("position", now.positionAt(at) + CatchUpLeadMs)
            ask(pc.id, "/play", body)
            if (!now.playing) ask(pc.id, "/control", JSONObject().put("action", "pause"))
        }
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
            // pairing again with the same computer replaces its old key, in the same place in the list
            val pcs = _state.value.pcs.let { list ->
                if (list.any { it.id == pcId }) list.map { if (it.id == pcId) pc else it } else list + pc
            }
            store.pcs = pcs
            store.setSkew(pcId, 0)
            store.activeId = pcId
            _state.update { it.copy(pcs = pcs, activeId = pcId, adding = false, live = it.live - pcId) }
            _library.value = LibraryState.Idle
            pc
        }
    }

    // buttons: each answers on screen at once, the computers' own answers follow a moment later

    fun toggle() {
        val now = System.currentTimeMillis()
        val playing = _state.value.now?.playing == true
        update { it.copy(playing = !it.playing, position = it.positionAt(now), readAt = now) }
        // a jam is told plainly to play or to pause, so one that was out of step comes back in step instead of flipping the other way
        if (_state.value.jamOthers.isEmpty()) command("toggle") else command(if (playing) "pause" else "play")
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
        _state.value.activeId?.let { seekHold = SeekHold(it, _state.value.now?.song?.id, now + SeekHoldMs) }
        command("seek", JSONObject().put("position", positionMs))
    }

    fun like(liked: Boolean) {
        update { it.copy(liked = liked) }
        command("like", JSONObject().put("value", liked), toJam = false)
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

    // a place in the queue only means something on the active computer, so these two don't go to the jam
    fun jump(index: Int) {
        update { now -> now.upNext.firstOrNull { it.index == index }?.let { now.movedTo(it) } ?: now }
        send("/jump", JSONObject().put("index", index), toJam = false)
    }

    fun remove(index: Int) {
        update { now -> now.copy(upNext = now.upNext.filterNot { it.index == index }) }
        send("/remove", JSONObject().put("index", index), toJam = false)
    }

    // a list from the library plays on the computer (and the jam) from the song picked; a long one goes as a window around that song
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

    // to the end of the queue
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
        val pc = _state.value.pc ?: return
        _library.value = LibraryState.Loading
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    // a big library takes the computer a moment to gather, so this one call waits longer
                    LinkHttp.call("${pc.base()}/library.json", credentials(pc), readTimeoutMs = 30_000)
                }
            }
            // the answer is for a computer no longer shown
            if (_state.value.activeId != pc.id) return@launch
            val reply = result.getOrNull()
            _library.value = when {
                reply == null -> LibraryState.Failed("No se pudo conectar con ${pc.name}.")
                reply.code == 403 -> LibraryState.Failed("En Mochy PC está desactivado compartir la biblioteca con este dispositivo (Settings › Device integration).")
                !reply.ok -> LibraryState.Failed("${pc.name} no entregó la biblioteca (${reply.code}).")
                else -> runCatching { LibraryState.Ready(Library.fromJson(JSONObject(reply.body))) }
                    .getOrElse { LibraryState.Failed("La biblioteca llegó incompleta.") }
            }
        }
    }

    private fun update(change: (NowPlaying) -> NowPlaying) {
        _state.update { state ->
            val id = state.activeId ?: return@update state
            val live = state.live[id] ?: return@update state
            val now = live.now ?: return@update state
            state.copy(live = state.live + (id to live.copy(now = change(now))))
        }
    }

    private fun command(action: String, extra: JSONObject = JSONObject(), toJam: Boolean = true) =
        send("/control", extra.put("action", action), toJam)

    // to the active computer, and to the jam unless the call only means something on the active one
    private fun send(path: String, body: JSONObject, toJam: Boolean = true) {
        val state = _state.value
        val targets = listOfNotNull(state.activeId) + if (toJam) state.jamOthers.map { it.id } else emptyList()
        targets.forEach { id ->
            scope.launch {
                ask(id, path, body)
                refresh(id)
            }
        }
    }

    // following the music: when the active computer goes quiet or away and another one is playing, that one is taken over

    private var quietSince = 0L

    private fun followMusic() {
        val state = _state.value
        if (!state.autoSwitch || state.jam.isNotEmpty() || state.pcs.size < 2) return
        val active = state.live[state.activeId]
        if (active?.playing == true) {
            quietSince = 0
            return
        }
        val now = System.currentTimeMillis()
        if (quietSince == 0L) quietSince = now
        if (now - quietSince < QuietForMs) return
        val others = state.pcs.filter { it.id != state.activeId }
        // the one that started playing last is the one being listened to
        val playing = others.filter { state.live[it.id]?.playing == true }.maxByOrNull { state.live[it.id]?.playingSince ?: 0L }
        // with the active one switched off or Mochy closed there, a computer that just has Mochy open will do
        val activeGone = active == null || active.reach == Reach.Offline || active.reach == Reach.Closed
        val open = if (activeGone) others.firstOrNull { state.live[it.id]?.reach == Reach.Ok } else null
        val next = playing ?: open ?: return
        quietSince = 0
        select(next.id, said = true)
    }

    private fun notice(text: String) {
        _state.update { it.copy(notice = text) }
        noticeJob?.cancel()
        noticeJob = scope.launch {
            delay(NoticeMs)
            _state.update { it.copy(notice = null) }
        }
    }

    // talking to the computers

    private suspend fun refresh(id: String) {
        val answer = ask(id, "/now", null) ?: return
        val now = System.currentTimeMillis()
        var fresh = NowPlaying.fromJson(answer, now)
        seekHold?.takeIf { it.pcId == id }?.let { hold ->
            val shown = _state.value.live[id]?.now
            when {
                now > hold.until || fresh.song?.id != hold.songId || shown == null -> seekHold = null
                // the computer caught up: its answer is trusted again from here on
                abs(fresh.positionAt(now) - shown.positionAt(now)) <= SeekAgreeMs -> seekHold = null
                else -> fresh = fresh.copy(position = shown.positionAt(now), readAt = now)
            }
        }
        _state.update { state ->
            val before = state.live[id] ?: PcLive()
            val since = if (fresh.playing && before.now?.playing != true) now else before.playingSince
            state.copy(live = state.live + (id to before.copy(reach = Reach.Ok, now = fresh, playingSince = since)))
        }
    }

    private fun credentials(pc: PairedPc) = LinkCredentials(store.deviceId, pc.key, store.skewOf(pc.id))

    // one signed call to one computer; null when it didn't go through, with the reason left in the state
    private suspend fun ask(id: String, path: String, body: JSONObject?): JSONObject? = withContext(Dispatchers.IO) {
        asking.getOrPut(id) { Mutex() }.withLock {
            // a clock found to be off is put right and the call tried once more straight away
            for (attempt in 0 until 2) {
                val pc = _state.value.pcs.firstOrNull { it.id == id } ?: return@withLock null
                val reply = try {
                    LinkHttp.call("${pc.base()}$path", credentials(pc), body?.toString())
                } catch (e: IOException) {
                    reach(id, Reach.Offline)
                    findAgain(pc)
                    return@withLock null
                }
                when {
                    reply.ok -> return@withLock runCatching { JSONObject(reply.body.ifBlank { "{}" }) }.getOrDefault(JSONObject())
                    reply.code == 409 -> {
                        reach(id, Reach.Closed)
                        return@withLock null
                    }
                    reply.code == 403 -> {
                        reach(id, Reach.RemoteOff)
                        return@withLock null
                    }
                    reply.code == 401 -> {
                        val why = reply.header(LinkAuth.RefusedFor)
                        val there = reply.header(LinkAuth.RefusedAt)?.toLongOrNull()
                        if (why == "clock" && there != null) {
                            store.setSkew(id, there - System.currentTimeMillis())
                            continue
                        }
                        // only the computer itself saying it doesn't know this remote any more unpairs it
                        if (why == "unknown" && reply.header(LinkAuth.RefusedBy) == pc.id) forget(pc.id)
                        return@withLock null
                    }
                    else -> return@withLock null
                }
            }
            null
        }
    }

    private fun reach(id: String, reach: Reach) {
        _state.update { state ->
            val before = state.live[id] ?: PcLive()
            if (before.reach == reach) state else state.copy(live = state.live + (id to before.copy(reach = reach)))
        }
    }

    // a computer that moved to another address (a new dhcp lease, another network card) is found again by its id on the wi-fi
    private fun findAgain(pc: PairedPc) {
        if (finding[pc.id]?.isActive == true) return
        finding[pc.id] = scope.launch {
            val found = withTimeoutOrNull(FindForMs) {
                discoverPeers(context, LinkServices.Paired).first { list -> list.any { it.id == pc.id } }.first { it.id == pc.id }
            } ?: return@launch
            if (found.host == pc.host && found.port == pc.port) return@launch
            val pcs = _state.value.pcs.map { if (it.id == pc.id) it.copy(host = found.host, port = found.port) else it }
            store.pcs = pcs
            _state.update { it.copy(pcs = pcs) }
        }
    }

    private companion object {
        const val PollMs = 1_000L
        // the computers not being steered are asked every this many rounds
        const val OthersEvery = 4
        const val VolumeEveryMs = 120L
        const val FindForMs = 12_000L
        const val ListenNowherePort = 47_809
        const val MaxSent = 300
        const val MaxBefore = 50
        // past this the computer has surely sent where it really is, even while paused when it only reports every 30 s
        const val SeekHoldMs = 35_000L
        const val SeekAgreeMs = 2_500L
        // how long the active computer has to be quiet before the remote follows music on another one
        const val QuietForMs = 6_000L
        const val NoticeMs = 3_500L
        // a computer joining a jam is started this far ahead, about what reaching it and loading the song take
        const val CatchUpLeadMs = 1_200L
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
