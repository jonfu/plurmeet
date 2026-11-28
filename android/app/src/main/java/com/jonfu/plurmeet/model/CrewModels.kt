package com.jonfu.plurmeet.model

import com.jonfu.plurmeet.util.StaleAgeFormatter
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class Crew(
    val id: String,
    val name: String,
    val sessionCode: String,
    val createdAtEpochMs: Long,
    val expiresAtEpochMs: Long,
    val meetPoints: List<MeetPoint>,
    val members: List<Member>,
) {
    val isExpired: Boolean get() = System.currentTimeMillis() >= expiresAtEpochMs
}

@Serializable
data class Member(
    val id: String,
    val displayName: String,
    val isSelf: Boolean,
    val role: Role,
    /** Coarse color token for map pins (0…1 hue). */
    val avatarHue: Float,
) {
    @Serializable
    enum class Role { host, member }
}

@Serializable
data class MeetPoint(
    val id: String,
    val name: String,
    val latitude: Double,
    val longitude: Double,
    val note: String? = null,
)

@Serializable
data class LocationSample(
    val id: String,
    val memberId: String,
    val latitude: Double,
    val longitude: Double,
    val accuracy: Double,
    val recordedAtEpochMs: Long,
    val source: Source,
) {
    @Serializable
    enum class Source { gps, manual, peer }

    fun isLive(nowMs: Long = System.currentTimeMillis()): Boolean =
        StaleAgeFormatter.isLive(recordedAtEpochMs, nowMs)

    fun staleAgeLabel(nowMs: Long = System.currentTimeMillis()): String =
        StaleAgeFormatter.label(recordedAtEpochMs, nowMs)
}

data class PresenceEvent(
    val id: String = UUID.randomUUID().toString(),
    val memberId: String,
    val rssi: Int,
    val seenAtEpochMs: Long,
) {
    val proximityBucket: ProximityBucket get() = ProximityBucket.from(rssi)
}

enum class ProximityBucket(val title: String) {
    Near("Near"),
    Maybe("Maybe nearby"),
    Far("Far / weak"),
    Unknown("Unknown");

    companion object {
        fun from(rssi: Int): ProximityBucket = when {
            rssi >= -60 -> Near
            rssi >= -75 -> Maybe
            rssi >= -90 -> Far
            else -> Unknown
        }
    }
}

sealed class MemberPresenceStatus {
    data object Here : MemberPresenceStatus()
    data class Nearby(val bucket: ProximityBucket) : MemberPresenceStatus()
    data class LastSeen(val recordedAtEpochMs: Long) : MemberPresenceStatus()
    data object Unknown : MemberPresenceStatus()

    fun title(nowMs: Long = System.currentTimeMillis()): String = when (this) {
        Here -> "Here"
        is Nearby -> bucket.title
        is LastSeen -> StaleAgeFormatter.memberListAgeLine(recordedAtEpochMs, nowMs)
        Unknown -> "Unknown"
    }
}

/**
 * Opaque encrypted payload for BLE / HTTPS sync.
 * Field names match the iOS `SyncEnvelope` Codable shape.
 *
 * Date wire format: Apple Foundation reference-date seconds (seconds since
 * 2001-01-01T00:00:00Z) as JSON numbers — matching iOS JSONEncoder defaults
 * so Android ↔ iOS envelopes decode on both sides.
 */
@Serializable
data class SyncEnvelope(
    val id: String,
    val crewId: String,
    val senderId: String,
    /** Seconds since Apple reference date (2001-01-01 UTC). */
    val sentAt: Double,
    val ttlSeconds: Int,
    /** AES-GCM sealed box combined (nonce + ciphertext + tag), base64. */
    val ciphertextBase64: String,
) {
    fun isExpired(nowMs: Long = System.currentTimeMillis()): Boolean {
        val sentMs = AppleDate.referenceSecondsToEpochMs(sentAt)
        return nowMs - sentMs > ttlSeconds * 1000L
    }
}

@Serializable
data class MemberIntent(
    val id: String,
    val memberId: String,
    val meetPointId: String,
    val note: String? = null,
    val createdAtEpochMs: Long,
)

/** Converts between Unix epoch millis and Apple Foundation reference-date seconds. */
object AppleDate {
    /** 2001-01-01T00:00:00Z in Unix epoch seconds. */
    const val REFERENCE_EPOCH_SECONDS = 978_307_200.0

    fun epochMsToReferenceSeconds(epochMs: Long): Double =
        epochMs / 1000.0 - REFERENCE_EPOCH_SECONDS

    fun referenceSecondsToEpochMs(refSeconds: Double): Long =
        ((refSeconds + REFERENCE_EPOCH_SECONDS) * 1000.0).toLong()
}
