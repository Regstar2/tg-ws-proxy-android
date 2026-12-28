package com.amurcanov.tgwsproxy

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.security.KeyStore
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** The only plaintext representation passed to the native boundary is the RFC 1929 request. */
internal object Socks5Auth {
    fun packet(user: String, password: String): ByteArray? {
        fun field(s: String): ByteArray? {
            if (s.length !in 1..255 || !Charsets.UTF_8.newEncoder().canEncode(s)) return null
            return s.toByteArray(Charsets.UTF_8).takeIf { it.size <= 255 }
        }
        val u = field(user) ?: return null
        val p = field(password) ?: return null
        return try { byteArrayOf(1, u.size.toByte()) + u + byteArrayOf(p.size.toByte()) + p }
        finally { u.fill(0); p.fill(0) }
    }

    /** Decode only the login from a decrypted RFC 1929 frame for the editor. */
    fun savedUsername(frame: ByteArray): String? {
        if (frame.size !in 5..513 || frame[0] != 1.toByte()) return null
        val userSize = frame[1].toInt() and 0xff
        val passwordIndex = userSize + 2
        if (userSize == 0 || passwordIndex >= frame.size) return null
        val passwordSize = frame[passwordIndex].toInt() and 0xff
        if (passwordSize == 0 || frame.size != passwordIndex + 1 + passwordSize) return null
        return try {
            Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(frame, 2, userSize)).toString()
        } catch (_: CharacterCodingException) {
            null
        }
    }

    fun canReuseSavedPair(
        existing: CustomSocks5Proxy?,
        edited: CustomSocks5Proxy,
        savedUser: String?,
        enteredUser: String,
        enteredPassword: String,
    ): Boolean = existing?.authRef != null && existing.id == edited.id &&
        existing.host == edited.host && existing.port == edited.port &&
        savedUser != null && enteredUser == savedUser && enteredPassword.isEmpty()

    private const val PREFIX = "@custom_socks5_routes="

    // Intents, saved service snapshots, route comparisons and diagnostics keep only references.
    // Reject stale configuration rather than sending credentials to a changed endpoint.
    fun forNative(raw: String, records: List<CustomSocks5Proxy>, read: (CustomSocks5Proxy) -> ByteArray): String {
        if (PREFIX !in raw) return raw
        val byRoute = records.filter { it.visible }.associateBy { it.route.prefValue }
        return raw.split(',').joinToString(",") { token ->
            if (!token.startsWith(PREFIX)) token else PREFIX + token.removePrefix(PREFIX).split('~').joinToString("~") { entry ->
                val r = byRoute[entry.substringBefore('|')]
                require(r != null && CustomSocks5ProxyRepository.runtimeEntry(r) == entry) { "Invalid SOCKS5 settings" }
                if (r.authRef == null) entry else {
                    val bytes = read(r)
                    try { entry.substringBeforeLast('|') + "|auth|" + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes) }
                    finally { bytes.fill(0) }
                }
            }
        }
    }
}

/** Encrypted per-revision files: no Android backup, preference snapshot or diagnostic export. */
internal class Socks5CredentialVault(context: Context) {
    private val dir = File(context.noBackupFilesDir, "custom-socks5-auth")
    private fun file(ref: String): File {
        require(CustomSocks5Validation.validId(ref))
        return File(dir, ref)
    }
    private fun aad(proxy: CustomSocks5Proxy, ref: String) =
        "${proxy.id}|${proxy.host}|${proxy.port}|$ref".toByteArray(Charsets.UTF_8)

    fun put(proxy: CustomSocks5Proxy, packet: ByteArray): String {
        val ref = UUID.randomUUID().toString()
        val out = file(ref)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(create = true))
        cipher.updateAAD(aad(proxy, ref))
        check(cipher.iv.size == 12)
        val encrypted = cipher.doFinal(packet)
        check(dir.isDirectory || dir.mkdirs())
        try {
            out.outputStream().use { it.write(cipher.iv); it.write(encrypted); it.fd.sync() }
        } catch (e: Exception) { out.delete(); throw e }
        return ref
    }

    fun read(proxy: CustomSocks5Proxy): ByteArray {
        val ref = requireNotNull(proxy.authRef)
        val source = file(ref)
        require(source.length() in 33L..541L) { "Invalid credential record" }
        val bytes = source.readBytes()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(create = false), GCMParameterSpec(128, bytes, 0, 12))
        cipher.updateAAD(aad(proxy, ref))
        return cipher.doFinal(bytes, 12, bytes.size - 12)
    }

    fun readUsername(proxy: CustomSocks5Proxy): String? {
        val frame = read(proxy)
        return try { Socks5Auth.savedUsername(frame) } finally { frame.fill(0) }
    }

    fun remove(ref: String) { file(ref).delete() }

    private companion object {
        const val ALIAS = "custom_socks5_rfc1929_v1"
        @Synchronized fun key(create: Boolean): SecretKey {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
            check(create) { "Credential key unavailable" }
            val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
            generator.init(KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build())
            return generator.generateKey()
        }
    }
}
