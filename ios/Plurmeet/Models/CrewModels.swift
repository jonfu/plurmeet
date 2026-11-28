import Foundation
import CoreLocation

struct Crew: Identifiable, Codable, Hashable, Sendable {
    var id: UUID
    var name: String
    var sessionCode: String
    var createdAt: Date
    var expiresAt: Date
    var meetPoints: [MeetPoint]
    var members: [Member]

    var isExpired: Bool { Date.now >= expiresAt }
}

struct Member: Identifiable, Codable, Hashable, Sendable {
    var id: UUID
    var displayName: String
    var isSelf: Bool
    var role: Role
    /// Coarse color token for map pins (0...1 hue).
    var avatarHue: Double

    enum Role: String, Codable, Sendable {
        case host
        case member
    }
}

struct MeetPoint: Identifiable, Codable, Hashable, Sendable {
    var id: UUID
    var name: String
    var latitude: Double
    var longitude: Double
    var note: String?

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: latitude, longitude: longitude)
    }
}

struct LocationSample: Identifiable, Codable, Hashable, Sendable {
    var id: UUID
    var memberId: UUID
    var latitude: Double
    var longitude: Double
    var accuracy: Double
    var recordedAt: Date
    var source: Source

    enum Source: String, Codable, Sendable {
        case gps
        case manual
        case peer
    }

    var coordinate: CLLocationCoordinate2D {
        CLLocationCoordinate2D(latitude: latitude, longitude: longitude)
    }

    var isLive: Bool { StaleAgeFormatter.isLive(recordedAt) }

    var staleAgeLabel: String { StaleAgeFormatter.label(for: recordedAt) }
}

struct PresenceEvent: Identifiable, Hashable, Sendable {
    var id: UUID
    var memberId: UUID
    var rssi: Int
    var seenAt: Date

    var proximityBucket: ProximityBucket {
        ProximityBucket.from(rssi: rssi)
    }
}

enum ProximityBucket: String, Sendable {
    case near
    case maybe
    case far
    case unknown

    static func from(rssi: Int) -> ProximityBucket {
        // RSSI is not distance — coarse buckets only.
        if rssi >= -60 { return .near }
        if rssi >= -75 { return .maybe }
        if rssi >= -90 { return .far }
        return .unknown
    }

    var title: String {
        switch self {
        case .near: return "Near"
        case .maybe: return "Maybe nearby"
        case .far: return "Far / weak"
        case .unknown: return "Unknown"
        }
    }
}

enum MemberPresenceStatus: Sendable {
    case here
    case nearby(ProximityBucket)
    case lastSeen(Date)
    case unknown

    var title: String {
        switch self {
        case .here:
            return "Here"
        case .nearby(let bucket):
            return bucket.title
        case .lastSeen(let date):
            // Never hide staleness in the member list.
            return StaleAgeFormatter.memberListAgeLine(lastKnownAt: date)
        case .unknown:
            return "Unknown"
        }
    }
}

/// Opaque encrypted payload for BLE / Multipeer / HTTPS sync.
struct SyncEnvelope: Identifiable, Codable, Hashable, Sendable {
    var id: UUID
    var crewId: UUID
    var senderId: UUID
    var sentAt: Date
    var ttlSeconds: Int
    /// AES-GCM sealed box combined (nonce + ciphertext + tag), base64.
    var ciphertextBase64: String

    var isExpired: Bool {
        Date.now.timeIntervalSince(sentAt) > TimeInterval(ttlSeconds)
    }
}

struct MemberIntent: Identifiable, Codable, Hashable, Sendable {
    var id: UUID
    var memberId: UUID
    var meetPointId: UUID
    var note: String?
    var createdAt: Date
}
