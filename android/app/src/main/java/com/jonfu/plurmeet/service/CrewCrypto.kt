package com.jonfu.plurmeet.service

import com.jonfu.plurmeet.model.AppleDate
import com.jonfu.plurmeet.model.SyncEnvelope
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.UUID
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Crew-scoped symmetric crypto for location / intent envelopes.
 * Matches iOS CryptoKit AES-GCM combined format (12-byte nonce + ciphertext + 16-byte tag).
 * Server and peers only ever see ciphertext.
 */
@Serializable
data class CrewKeyMaterial(
    val crewId: String,
    /** Raw 32-byte AES key, base64. */
    val symmetricKeyBase64: String,
    /** 16-byte BLE salt, base64. */
    val bleSaltBase64: String,
    val createdAtEpochMs: Long,
) {
    fun symmetricKeyBytes(): ByteArray =
        Base64.getDecoder().decode(symmetricKeyBase64)

    fun bleSaltBytes(): ByteArray =
        Base64.getDecoder().decode(bleSaltBase64)

    /**
     * Deterministic BLE service UUID derived from crew id + salt
     * (SHA-256 of `"plurmeet.ble.v1" || crewId.uuidString || bleSalt`, truncated,
     * with RFC 4122 version/variant nibbles). Must match iOS `CrewKeyMaterial.bleServiceUUID()`.
     *
     * Important: Apple `UUID.uuidString` is **uppercase**. Hash input uses uppercase.
     */
    fun bleServiceUuid(): UUID {
        val digest = MessageDigest.getInstance("SHA-256")
        digest.update("plurmeet.ble.v1".toByteArray(Charsets.UTF_8))
        digest.update(crewId.uppercase().toByteArray(Charsets.UTF_8))
        digest.update(bleSaltBytes())
        val hash = digest.digest()
        val bytes = hash.copyOf(16)
        bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x40).toByte()
        bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte()
        return uuidFromBytes(bytes)
    }

    companion object {
        fun generate(crewId: String = UUID.randomUUID().toString().uppercase()): CrewKeyMaterial {
            val keyGen = KeyGenerator.getInstance("AES")
            keyGen.init(256)
            val key = keyGen.generateKey().encoded
            val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
            return CrewKeyMaterial(
                crewId = crewId.uppercase(),
                symmetricKeyBase64 = Base64.getEncoder().encodeToString(key),
                bleSaltBase64 = Base64.getEncoder().encodeToString(salt),
                createdAtEpochMs = System.currentTimeMillis(),
            )
        }

        private fun uuidFromBytes(bytes: ByteArray): UUID {
            require(bytes.size == 16)
            var msb = 0L
            var lsb = 0L
            for (i in 0 until 8) msb = (msb shl 8) or (bytes[i].toLong() and 0xff)
            for (i in 8 until 16) lsb = (lsb shl 8) or (bytes[i].toLong() and 0xff)
            return UUID(msb, lsb)
        }
    }
}

object CrewCrypto {
    private const val GCM_TAG_BITS = 128
    private const val NONCE_BYTES = 12

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    @Serializable
    data class LocationPayload(
        val memberId: String,
        val latitude: Double,
        val longitude: Double,
        val accuracy: Double,
        /** Apple reference-date seconds — matches iOS `Date` Codable default. */
        val recordedAt: Double,
        val displayName: String,
    )

    fun sealLocation(payload: LocationPayload, material: CrewKeyMaterial): SyncEnvelope {
        val plain = json.encodeToString(payload).toByteArray(Charsets.UTF_8)
        val key: SecretKey = SecretKeySpec(material.symmetricKeyBytes(), "AES")
        val nonce = ByteArray(NONCE_BYTES).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, nonce))
        val ciphertextAndTag = cipher.doFinal(plain)
        // CryptoKit combined = nonce || ciphertext || tag
        val combined = nonce + ciphertextAndTag
        return SyncEnvelope(
            id = UUID.randomUUID().toString().uppercase(),
            crewId = material.crewId.uppercase(),
            senderId = payload.memberId.uppercase(),
            sentAt = AppleDate.epochMsToReferenceSeconds(System.currentTimeMillis()),
            ttlSeconds = 6 * 60 * 60,
            ciphertextBase64 = Base64.getEncoder().encodeToString(combined),
        )
    }

    fun openLocation(envelope: SyncEnvelope, material: CrewKeyMaterial): LocationPayload {
        if (!envelope.crewId.equals(material.crewId, ignoreCase = true)) {
            throw CryptoException.CrewMismatch
        }
        val combined = Base64.getDecoder().decode(envelope.ciphertextBase64)
        if (combined.size < NONCE_BYTES + 16) throw CryptoException.InvalidCiphertext
        val nonce = combined.copyOfRange(0, NONCE_BYTES)
        val ciphertextAndTag = combined.copyOfRange(NONCE_BYTES, combined.size)
        val key: SecretKey = SecretKeySpec(material.symmetricKeyBytes(), "AES")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(GCM_TAG_BITS, nonce))
        val plain = try {
            cipher.doFinal(ciphertextAndTag)
        } catch (e: Exception) {
            throw CryptoException.InvalidCiphertext
        }
        return json.decodeFromString(String(plain, Charsets.UTF_8))
    }

    sealed class CryptoException : Exception() {
        data object SealFailed : CryptoException()
        data object InvalidCiphertext : CryptoException()
        data object CrewMismatch : CryptoException()
    }
}
