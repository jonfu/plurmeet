import Foundation
import CryptoKit

/// Crew-scoped symmetric crypto for location / intent envelopes.
/// Server and peers only ever see ciphertext.
struct CrewKeyMaterial: Codable, Sendable {
    var crewId: UUID
    var symmetricKeyData: Data
    var bleSalt: Data
    var createdAt: Date

    static func generate(crewId: UUID) -> CrewKeyMaterial {
        let key = SymmetricKey(size: .bits256)
        return CrewKeyMaterial(
            crewId: crewId,
            symmetricKeyData: key.withUnsafeBytes { Data($0) },
            bleSalt: Data((0..<16).map { _ in UInt8.random(in: 0...255) }),
            createdAt: .now
        )
    }

    var symmetricKey: SymmetricKey {
        SymmetricKey(data: symmetricKeyData)
    }

    /// Deterministic BLE service UUID derived from crew id + salt (v5-style namespace hash truncated).
    func bleServiceUUID() -> UUID {
        var hasher = SHA256()
        hasher.update(data: Data("plurmeet.ble.v1".utf8))
        hasher.update(data: crewId.uuidString.data(using: .utf8) ?? Data())
        hasher.update(data: bleSalt)
        let digest = hasher.finalize()
        var bytes = Array(digest.prefix(16))
        // RFC 4122 variant + version nibble (version 4-ish layout for CoreBluetooth friendliness)
        bytes[6] = (bytes[6] & 0x0F) | 0x40
        bytes[8] = (bytes[8] & 0x3F) | 0x80
        return UUID(uuid: (
            bytes[0], bytes[1], bytes[2], bytes[3],
            bytes[4], bytes[5], bytes[6], bytes[7],
            bytes[8], bytes[9], bytes[10], bytes[11],
            bytes[12], bytes[13], bytes[14], bytes[15]
        ))
    }
}

enum CrewCrypto {
    struct LocationPayload: Codable, Sendable {
        var memberId: UUID
        var latitude: Double
        var longitude: Double
        var accuracy: Double
        var recordedAt: Date
        var displayName: String
    }

    static func sealLocation(_ payload: LocationPayload, with material: CrewKeyMaterial) throws -> SyncEnvelope {
        let json = try JSONEncoder().encode(payload)
        let sealed = try AES.GCM.seal(json, using: material.symmetricKey)
        guard let combined = sealed.combined else {
            throw CryptoError.sealFailed
        }
        return SyncEnvelope(
            id: UUID(),
            crewId: material.crewId,
            senderId: payload.memberId,
            sentAt: .now,
            ttlSeconds: 6 * 60 * 60,
            ciphertextBase64: combined.base64EncodedString()
        )
    }

    static func openLocation(_ envelope: SyncEnvelope, with material: CrewKeyMaterial) throws -> LocationPayload {
        guard envelope.crewId == material.crewId else { throw CryptoError.crewMismatch }
        guard let data = Data(base64Encoded: envelope.ciphertextBase64) else {
            throw CryptoError.invalidCiphertext
        }
        let box = try AES.GCM.SealedBox(combined: data)
        let plain = try AES.GCM.open(box, using: material.symmetricKey)
        return try JSONDecoder().decode(LocationPayload.self, from: plain)
    }

    enum CryptoError: Error {
        case sealFailed
        case invalidCiphertext
        case crewMismatch
    }
}

enum CrewKeychain {
    private static func account(for crewId: UUID) -> String { "crew-key-\(crewId.uuidString)" }

    static func save(_ material: CrewKeyMaterial) throws {
        let data = try JSONEncoder().encode(material)
        try KeychainStore.save(data: data, account: account(for: material.crewId))
    }

    static func load(crewId: UUID) throws -> CrewKeyMaterial {
        let data = try KeychainStore.load(account: account(for: crewId))
        return try JSONDecoder().decode(CrewKeyMaterial.self, from: data)
    }

    static func delete(crewId: UUID) {
        KeychainStore.delete(account: account(for: crewId))
    }
}
