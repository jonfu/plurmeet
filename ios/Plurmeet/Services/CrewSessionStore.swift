import Foundation
import Observation
import CoreLocation

/// Central session state: crew bootstrap, last-known samples, festival radios, sync.
@MainActor
@Observable
final class CrewSessionStore {
    var crew: Crew?
    var keyMaterial: CrewKeyMaterial?
    var selfMemberId: UUID = UUID()
    var displayName: String = "You"

    /// Last-known samples keyed by member id (self + peers).
    var lastKnownByMember: [UUID: LocationSample] = [:]
    var presenceByMember: [UUID: PresenceEvent] = [:]
    var networkStatus: NetworkStatus = .offlineLocal
    var dutyCycle: FestivalDutyCycle = .normal
    var festivalModeActive = false
    var statusMessage: String?
    var syncClient = SyncClient()

    let location = LocationService()
    let ble = BLEPresenceService()
    let multipeer = MultipeerSyncService()

    // MARK: - Crew bootstrap

    func createCrew(name: String, hoursUntilExpiry: Double = 72) {
        let crewId = UUID()
        let code = Self.makeSessionCode()
        let selfMember = Member(
            id: selfMemberId,
            displayName: displayName,
            isSelf: true,
            role: .host,
            avatarHue: Double.random(in: 0...1)
        )
        let meetPoints = Self.defaultMeetPoints()
        let newCrew = Crew(
            id: crewId,
            name: name,
            sessionCode: code,
            createdAt: .now,
            expiresAt: Date.now.addingTimeInterval(hoursUntilExpiry * 3600),
            meetPoints: meetPoints,
            members: [selfMember]
        )
        let material = CrewKeyMaterial.generate(crewId: crewId)
        try? CrewKeychain.save(material)
        crew = newCrew
        keyMaterial = material
        statusMessage = "Crew created — share \(code)"
    }

    func joinCrew(sessionCode: String, crewName: String = "Festival Crew") {
        // v1 stub: local join without server. Real join will fetch key material via thin sync / QR payload.
        let crewId = UUID()
        let material = CrewKeyMaterial.generate(crewId: crewId)
        try? CrewKeychain.save(material)
        let selfMember = Member(
            id: selfMemberId,
            displayName: displayName,
            isSelf: true,
            role: .member,
            avatarHue: Double.random(in: 0...1)
        )
        // Placeholder host so the map/list aren’t empty in demos.
        let host = Member(
            id: UUID(),
            displayName: "Host",
            isSelf: false,
            role: .host,
            avatarHue: 0.55
        )
        crew = Crew(
            id: crewId,
            name: crewName,
            sessionCode: sessionCode.uppercased(),
            createdAt: .now,
            expiresAt: Date.now.addingTimeInterval(72 * 3600),
            meetPoints: Self.defaultMeetPoints(),
            members: [host, selfMember]
        )
        keyMaterial = material
        statusMessage = "Joined crew \(sessionCode.uppercased()) (local stub — exchange keys via QR in a fuller build)"
    }

    func leaveCrew() {
        stopFestivalMode()
        if let id = crew?.id {
            CrewKeychain.delete(crewId: id)
        }
        crew = nil
        keyMaterial = nil
        lastKnownByMember = [:]
        presenceByMember = [:]
    }

    // MARK: - Festival mode

    func startFestivalMode() {
        guard let material = keyMaterial, let crew else {
            statusMessage = "Join or create a crew first"
            return
        }
        festivalModeActive = true
        location.memberId = selfMemberId
        location.applyDutyCycle(dutyCycle)
        location.requestWhenInUse()
        location.start()

        ble.configure(material: material)
        ble.start(dutyCycle: dutyCycle)

        multipeer.configure(crewId: crew.id, displayName: displayName)
        multipeer.start()

        networkStatus = .searchingNearby
        statusMessage = "Festival Mode on (\(dutyCycle.title))"
        ingestLocalLocationIfNeeded()
        Task { await publishSelfLocation() }
    }

    func stopFestivalMode() {
        festivalModeActive = false
        location.stop()
        ble.stop()
        multipeer.stop()
        networkStatus = .offlineLocal
    }

    func setDutyCycle(_ cycle: FestivalDutyCycle) {
        dutyCycle = cycle
        location.applyDutyCycle(cycle)
        ble.setDutyCycle(cycle)
        if festivalModeActive {
            statusMessage = "Duty cycle → \(cycle.title)"
        }
    }

    // MARK: - Location + envelopes

    func ingestLocalLocationIfNeeded() {
        guard let sample = location.lastSample else { return }
        lastKnownByMember[selfMemberId] = sample
    }

    func publishSelfLocation() async {
        ingestLocalLocationIfNeeded()
        guard let sample = lastKnownByMember[selfMemberId],
              let material = keyMaterial else { return }
        do {
            let payload = CrewCrypto.LocationPayload(
                memberId: sample.memberId,
                latitude: sample.latitude,
                longitude: sample.longitude,
                accuracy: sample.accuracy,
                recordedAt: sample.recordedAt,
                displayName: displayName
            )
            let envelope = try CrewCrypto.sealLocation(payload, with: material)
            ble.updateOutboundLastKnown(envelope)
            multipeer.send(envelope)
            // Opportunistic HTTPS — fails softly until baseURL is set.
            do {
                try await syncClient.upload(envelope)
                networkStatus = .onlineSync
            } catch SyncClient.SyncError.serverURLNotConfigured {
                // Expected in v1 scaffold.
            } catch {
                statusMessage = "Peer radios OK; cloud sync: \(error.localizedDescription)"
            }
        } catch {
            statusMessage = "Encrypt failed: \(error.localizedDescription)"
        }
    }

    func ingestPeerEnvelope(_ envelope: SyncEnvelope) {
        guard let material = keyMaterial else { return }
        do {
            let payload = try CrewCrypto.openLocation(envelope, with: material)
            let sample = LocationSample(
                id: UUID(),
                memberId: payload.memberId,
                latitude: payload.latitude,
                longitude: payload.longitude,
                accuracy: payload.accuracy,
                recordedAt: payload.recordedAt,
                source: .peer
            )
            lastKnownByMember[payload.memberId] = sample
            // Ensure member appears in roster for map/list.
            if var crew, !crew.members.contains(where: { $0.id == payload.memberId }) {
                crew.members.append(
                    Member(
                        id: payload.memberId,
                        displayName: payload.displayName,
                        isSelf: false,
                        role: .member,
                        avatarHue: Double.random(in: 0...1)
                    )
                )
                self.crew = crew
            }
        } catch {
            statusMessage = "Could not decrypt peer envelope"
        }
    }

    func pollRadios() {
        ingestLocalLocationIfNeeded()
        if let env = ble.lastReceivedEnvelope {
            ingestPeerEnvelope(env)
            ble.lastReceivedEnvelope = nil
        }
        if let env = multipeer.lastReceivedEnvelope {
            ingestPeerEnvelope(env)
            multipeer.lastReceivedEnvelope = nil
        }
        // Map BLE peripheral UUIDs into presence (demo-level).
        for (_, event) in ble.seenPeerIDs {
            presenceByMember[event.memberId] = event
        }
        if !ble.seenPeerIDs.isEmpty || !multipeer.connectedPeers.isEmpty {
            if networkStatus != .onlineSync {
                networkStatus = .searchingNearby
            }
        }
    }

    func presenceStatus(for member: Member) -> MemberPresenceStatus {
        if member.isSelf { return .here }
        if let presence = presenceByMember[member.id],
           Date.now.timeIntervalSince(presence.seenAt) < 30 {
            return .nearby(presence.proximityBucket)
        }
        if let sample = lastKnownByMember[member.id] {
            return .lastSeen(sample.recordedAt)
        }
        return .unknown
    }

    func goToMeetPoint(_ point: MeetPoint) async {
        statusMessage = "Heading to \(point.name) — broadcasting intent"
        await publishSelfLocation()
    }

    // MARK: - Helpers

    static func makeSessionCode() -> String {
        let alphabet = Array("ABCDEFGHJKLMNPQRSTUVWXYZ23456789")
        return String((0..<6).map { _ in alphabet.randomElement()! })
    }

    static func defaultMeetPoints() -> [MeetPoint] {
        // Demo pins near a fictional festival grounds (Golden Gate Park-ish).
        [
            MeetPoint(id: UUID(), name: "Ferris Wheel", latitude: 37.7694, longitude: -122.4862, note: "Main visual landmark"),
            MeetPoint(id: UUID(), name: "Camp B", latitude: 37.7710, longitude: -122.4825, note: "Crew tents"),
            MeetPoint(id: UUID(), name: "Med Tent", latitude: 37.7680, longitude: -122.4840, note: "If anyone is hurt")
        ]
    }

    /// Seed a stale peer pin so Map/list demos show “(x minutes ago)” without a second phone.
    func seedDemoStalePeer(minutesAgo: Int = 12) {
        guard var crew else { return }
        let peerId = UUID()
        let peer = Member(id: peerId, displayName: "Alex", isSelf: false, role: .member, avatarHue: 0.08)
        if !crew.members.contains(where: { $0.displayName == "Alex" }) {
            crew.members.append(peer)
            self.crew = crew
        }
        let id = crew.members.first(where: { $0.displayName == "Alex" })?.id ?? peerId
        lastKnownByMember[id] = LocationSample(
            id: UUID(),
            memberId: id,
            latitude: 37.7699,
            longitude: -122.4850,
            accuracy: 25,
            recordedAt: Date.now.addingTimeInterval(-TimeInterval(minutesAgo * 60)),
            source: .peer
        )
    }
}
