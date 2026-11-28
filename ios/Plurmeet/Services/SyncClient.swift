import Foundation

/// Thin HTTPS client for opportunistic encrypted blob sync.
/// TODO: set `baseURL` to the production Worker once the thin sync server exists.
struct SyncClient: Sendable {
    /// TODO: Replace with the real sync server URL (e.g. Cloudflare Worker).
    var baseURL: URL? = nil

    struct UploadBody: Codable, Sendable {
        var crewId: UUID
        var envelope: SyncEnvelope
    }

    enum SyncError: Error, LocalizedError {
        case serverURLNotConfigured
        case httpStatus(Int)
        case decoding

        var errorDescription: String? {
            switch self {
            case .serverURLNotConfigured:
                return "Sync server URL not configured (TODO)"
            case .httpStatus(let code):
                return "Sync HTTP \(code)"
            case .decoding:
                return "Failed to decode sync response"
            }
        }
    }

    func upload(_ envelope: SyncEnvelope) async throws {
        guard let baseURL else { throw SyncError.serverURLNotConfigured }
        var request = URLRequest(url: baseURL.appending(path: "v1/envelopes"))
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.httpBody = try JSONEncoder().encode(UploadBody(crewId: envelope.crewId, envelope: envelope))
        let (_, response) = try await URLSession.shared.data(for: request)
        let code = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard (200..<300).contains(code) else { throw SyncError.httpStatus(code) }
    }

    func fetchSince(crewId: UUID, since: Date) async throws -> [SyncEnvelope] {
        guard let baseURL else { throw SyncError.serverURLNotConfigured }
        var components = URLComponents(url: baseURL.appending(path: "v1/envelopes"), resolvingAgainstBaseURL: false)!
        components.queryItems = [
            URLQueryItem(name: "crewId", value: crewId.uuidString),
            URLQueryItem(name: "since", value: ISO8601DateFormatter().string(from: since))
        ]
        guard let url = components.url else { throw SyncError.serverURLNotConfigured }
        let (data, response) = try await URLSession.shared.data(from: url)
        let code = (response as? HTTPURLResponse)?.statusCode ?? 0
        guard (200..<300).contains(code) else { throw SyncError.httpStatus(code) }
        return try JSONDecoder().decode([SyncEnvelope].self, from: data)
    }
}
