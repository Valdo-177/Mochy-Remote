package com.valdo.mochyremote.link

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

// the computer this remote is paired with, and where it was last found on the wi-fi
data class PairedPc(val id: String, val name: String, val host: String, val port: Int, val key: String) {
    fun base() = LinkHttp.baseUrl(host, port)

    fun toJson(): String = JSONObject()
        .put("id", id).put("name", name).put("host", host).put("port", port).put("key", key)
        .toString()

    companion object {
        fun fromJson(text: String?): PairedPc? = runCatching {
            val json = JSONObject(text ?: return null)
            PairedPc(json.getString("id"), json.getString("name"), json.getString("host"), json.getInt("port"), json.getString("key"))
        }.getOrNull()
    }
}

// what survives a restart: this remote's own id, the paired computer and the remote's switches
class RemoteStore(context: Context) {
    private val prefs = context.getSharedPreferences("mochy_remote", Context.MODE_PRIVATE)
    private val resolver = context.contentResolver

    // stable across renames, the computer knows this remote by it
    val deviceId: String
        get() = prefs.getString("device_id", null) ?: UUID.randomUUID().toString().also { prefs.edit { putString("device_id", it) } }

    // what the computer lists it as: the phone's own name when it has one, so "Mochy Remote" can't be mixed up with the phone app
    val deviceName: String
        get() {
            val named = runCatching { Settings.Global.getString(resolver, Settings.Global.DEVICE_NAME) }.getOrNull()
            val phone = named?.takeIf { it.isNotBlank() } ?: Build.MODEL.orEmpty().ifBlank { "Android" }
            return "Mochy Remote · $phone"
        }

    // every computer paired with this remote, in the order they were paired; the one stored by 0.1 and 0.2 is carried over
    var pcs: List<PairedPc>
        get() {
            prefs.getString("pcs", null)?.let { text ->
                return runCatching {
                    val array = JSONArray(text)
                    (0 until array.length()).mapNotNull { PairedPc.fromJson(array.optString(it)) }
                }.getOrDefault(emptyList())
            }
            return listOfNotNull(PairedPc.fromJson(prefs.getString("pc", null)))
        }
        set(value) = prefs.edit {
            putString("pcs", JSONArray().apply { value.forEach { put(it.toJson()) } }.toString())
            remove("pc")
        }

    // the computer the buttons go to
    var activeId: String?
        get() = prefs.getString("active", null)
        set(value) = prefs.edit { if (value == null) remove("active") else putString("active", value) }

    // the computers that take every button together with the active one
    var jam: Set<String>
        get() = prefs.getStringSet("jam", emptySet()).orEmpty().toSet()
        set(value) = prefs.edit { putStringSet("jam", value) }

    // following the computer that's playing, on by default
    var autoSwitch: Boolean
        get() = prefs.getBoolean("auto_switch", true)
        set(value) = prefs.edit { putBoolean("auto_switch", value) }

    // each computer's clock runs its own amount ahead of this phone's
    fun skewOf(id: String): Long = prefs.getLong("skew_$id", prefs.getLong("skew", 0L))
    fun setSkew(id: String, ms: Long) = prefs.edit { putLong("skew_$id", ms) }

    // opening by itself after the phone starts, on by default since this phone is a dedicated screen
    var openOnBoot: Boolean
        get() = prefs.getBoolean("open_on_boot", true)
        set(value) = prefs.edit { putBoolean("open_on_boot", value) }
}
