// LinkAuth.kt
// Taken from Mochy Music (realidkroo/Mochy-Music, GPL-3.0), link/LinkAuth.kt, trimmed to the side a remote needs:
// signing its own calls and working out the key at pairing. The scheme must stay byte-for-byte the same as the
// computer's (core/src/link/auth.rs in Mochy-Desktop), so nothing here is restyled.

package com.valdo.mochyremote.link

import android.util.Base64
import java.net.URLDecoder
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

// this remote's id, the key it shares with the computer, and how far the computer's clock runs ahead of this one's
class LinkCredentials(val id: String, val key: String, val skewMs: Long = 0)

// how paired devices prove a call is theirs: an hmac over the call with the time and a nonce, so a copied call is no good to anyone listening on the wi-fi
object LinkAuth {
    const val Header = "X-Mochy-Auth"

    // a turned away call says who turned it away, why, and the time there
    const val RefusedBy = "X-Mochy-Id"
    const val RefusedFor = "X-Mochy-Reason"
    const val RefusedAt = "X-Mochy-Time"

    private const val Scheme = "v2"
    private const val MacName = "HmacSHA256"

    // the fields of a signed player link; never part of what a call signs
    private val LinkFields = setOf("d", "e", "s")

    private val random = SecureRandom()
    private val NoBody = ByteArray(0)

    // the header for one call, made fresh each time
    fun header(credentials: LinkCredentials, method: String, path: String, query: Map<String, String>, body: ByteArray?): String {
        val time = System.currentTimeMillis() + credentials.skewMs
        val nonce = hex(ByteArray(12).also(random::nextBytes))
        val mac = sign(credentials.key, canonical(method, path, query, time, nonce, body ?: NoBody))
        return "$Scheme ${credentials.id} $time $nonce $mac"
    }

    // a query string split the one way both sides agree on, so what's signed is what's checked
    fun parseQuery(encoded: String?): Map<String, String> =
        encoded.orEmpty().split('&').filter { it.isNotEmpty() }.mapNotNull { pair ->
            val key = runCatching { URLDecoder.decode(pair.substringBefore('='), "UTF-8") }.getOrNull() ?: return@mapNotNull null
            val value = runCatching { URLDecoder.decode(pair.substringAfter('=', ""), "UTF-8") }.getOrNull() ?: return@mapNotNull null
            key to value
        }.toMap()

    private fun canonical(method: String, path: String, query: Map<String, String>, time: Long, nonce: String, body: ByteArray): String {
        val fields = query.filterKeys { it !in LinkFields }.toSortedMap().entries.joinToString("&") { "${it.key}=${it.value}" }
        return listOf(method.uppercase(), path, fields, time.toString(), nonce, hex(MessageDigest.getInstance("SHA-256").digest(body))).joinToString("\n")
    }

    private fun sign(key: String, text: String): String {
        val mac = Mac.getInstance(MacName)
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), MacName))
        return hex(mac.doFinal(text.toByteArray(Charsets.UTF_8)))
    }

    // pairing: each side makes a key pair and sends only its public half; both then work out the same key from the two halves and the code on the screen
    fun newKeyPair(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }.generateKeyPair()

    fun publicText(pair: KeyPair): String = Base64.encodeToString(pair.public.encoded, Base64.NO_WRAP)

    // null when the other side's public half doesn't parse
    fun sharedKey(pair: KeyPair, otherPublic: String, code: String, ids: List<String>): String? = runCatching {
        val other = KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.decode(otherPublic, Base64.NO_WRAP)))
        val agreement = KeyAgreement.getInstance("ECDH")
        agreement.init(pair.private)
        agreement.doPhase(other, true)
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("mochy-link-v2".toByteArray())
        digest.update(agreement.generateSecret())
        digest.update(code.trim().toByteArray())
        ids.sorted().forEach { digest.update(it.toByteArray()) }
        hex(digest.digest())
    }.getOrNull()

    private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }
}
