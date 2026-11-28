package dev.waypoint.core.data.backup

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.serialization.json.Json

/**
 * File layout: "WPBK" | version(1) | iterations(4) | salt(16) | iv(12) | AES-256-GCM(gzip(json)).
 * The header is authenticated as GCM associated data, so tampering with it fails decryption.
 * Key = PBKDF2-HMAC-SHA256(password, salt, iterations). No password recovery — by design.
 */
object BackupCodec {
    private val MAGIC = "WPBK".toByteArray()
    private const val VERSION: Byte = 1
    /** OWASP 2023 guidance for PBKDF2-SHA256. */
    const val DEFAULT_ITERATIONS = 210_000
    private const val SALT = 16
    private const val IV = 12
    private const val TAG_BITS = 128
    const val MIN_PASSWORD = 8

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    sealed interface DecodeResult {
        data class Ok(val document: BackupDocument) : DecodeResult
        data object WrongPasswordOrCorrupt : DecodeResult
        data object NotABackup : DecodeResult
        data class UnsupportedVersion(val version: Int) : DecodeResult
    }

    fun encode(doc: BackupDocument, password: CharArray, iterations: Int = DEFAULT_ITERATIONS, random: SecureRandom = SecureRandom()): ByteArray {
        require(password.size >= MIN_PASSWORD) { "Password must be at least $MIN_PASSWORD characters" }
        val salt = ByteArray(SALT).also(random::nextBytes)
        val iv = ByteArray(IV).also(random::nextBytes)
        val header = ByteBuffer.allocate(MAGIC.size + 1 + 4 + SALT + IV).put(MAGIC).put(VERSION).putInt(iterations).put(salt).put(iv).array()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
        cipher.updateAAD(header)
        val body = cipher.doFinal(gzip(json.encodeToString(BackupDocument.serializer(), doc).toByteArray()))
        return header + body
    }

    fun decode(bytes: ByteArray, password: CharArray): DecodeResult {
        val headerSize = MAGIC.size + 1 + 4 + SALT + IV
        if (bytes.size <= headerSize || !bytes.copyOfRange(0, MAGIC.size).contentEquals(MAGIC)) return DecodeResult.NotABackup
        val buf = ByteBuffer.wrap(bytes)
        buf.position(MAGIC.size)
        val version = buf.get().toInt()
        if (version != VERSION.toInt()) return DecodeResult.UnsupportedVersion(version)
        val iterations = buf.int
        if (iterations !in 10_000..10_000_000) return DecodeResult.NotABackup
        val salt = ByteArray(SALT).also { buf.get(it) }
        val iv = ByteArray(IV).also { buf.get(it) }
        return try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(password, salt, iterations), GCMParameterSpec(TAG_BITS, iv))
            cipher.updateAAD(bytes.copyOfRange(0, headerSize))
            val plain = gunzip(cipher.doFinal(bytes, headerSize, bytes.size - headerSize))
            val doc = json.decodeFromString(BackupDocument.serializer(), String(plain))
            if (doc.formatVersion > BackupDocument.CURRENT_VERSION) DecodeResult.UnsupportedVersion(doc.formatVersion) else DecodeResult.Ok(doc)
        } catch (_: GeneralSecurityException) {
            DecodeResult.WrongPasswordOrCorrupt
        } catch (_: kotlinx.serialization.SerializationException) {
            DecodeResult.WrongPasswordOrCorrupt
        }
    }

    private fun key(password: CharArray, salt: ByteArray, iterations: Int): SecretKeySpec {
        val spec = PBEKeySpec(password, salt, iterations, 256)
        try {
            return SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }

    private fun gzip(b: ByteArray): ByteArray = ByteArrayOutputStream().also { o -> GZIPOutputStream(o).use { it.write(b) } }.toByteArray()
    private fun gunzip(b: ByteArray): ByteArray = GZIPInputStream(b.inputStream()).use { it.readBytes() }
}
