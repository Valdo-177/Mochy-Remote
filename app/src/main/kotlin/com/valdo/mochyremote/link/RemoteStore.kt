package com.valdo.mochyremote.link

import android.content.Context
import android.os.Build
import android.provider.Settings
import androidx.core.content.edit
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

    var pc: PairedPc?
        get() = PairedPc.fromJson(prefs.getString("pc", null))
        set(value) = prefs.edit { if (value == null) remove("pc") else putString("pc", value.toJson()) }

    var skewMs: Long
        get() = prefs.getLong("skew", 0L)
        set(value) = prefs.edit { putLong("skew", value) }

    // opening by itself after the phone starts, on by default since this phone is a dedicated screen
    var openOnBoot: Boolean
        get() = prefs.getBoolean("open_on_boot", true)
        set(value) = prefs.edit { putBoolean("open_on_boot", value) }
}
