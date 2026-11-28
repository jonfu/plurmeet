import Foundation
import MultipeerConnectivity
import Observation

/// Foreground Multipeer Connectivity sync of the same encrypted envelopes used over BLE.
/// Sessions drop when the app backgrounds — product copy must say so.
@MainActor
@Observable
final class MultipeerSyncService: NSObject {
    private static let serviceType = "plurmeet-crew" // Bonjour; keep ≤15 chars

    private var peerID: MCPeerID?
    private var session: MCSession?
    private var advertiser: MCNearbyServiceAdvertiser?
    private var browser: MCNearbyServiceBrowser?

    var isRunning = false
    var connectedPeers: [String] = []
    var lastReceivedEnvelope: SyncEnvelope?
    var lastError: String?

    private var crewId: UUID?
    private var memberDisplayName: String = "Raver"

    func configure(crewId: UUID, displayName: String) {
        self.crewId = crewId
        self.memberDisplayName = String(displayName.prefix(20))
    }

    func start() {
        stop()
        let peer = MCPeerID(displayName: memberDisplayName)
        peerID = peer
        let session = MCSession(peer: peer, securityIdentity: nil, encryptionPreference: .required)
        session.delegate = self
        self.session = session

        let info = ["crew": crewId?.uuidString ?? ""]
        let advertiser = MCNearbyServiceAdvertiser(peer: peer, discoveryInfo: info, serviceType: Self.serviceType)
        advertiser.delegate = self
        advertiser.startAdvertisingPeer()
        self.advertiser = advertiser

        let browser = MCNearbyServiceBrowser(peer: peer, serviceType: Self.serviceType)
        browser.delegate = self
        browser.startBrowsingForPeers()
        self.browser = browser

        isRunning = true
    }

    func stop() {
        advertiser?.stopAdvertisingPeer()
        browser?.stopBrowsingForPeers()
        session?.disconnect()
        advertiser = nil
        browser = nil
        session = nil
        peerID = nil
        connectedPeers = []
        isRunning = false
    }

    func send(_ envelope: SyncEnvelope) {
        guard let session, !session.connectedPeers.isEmpty else { return }
        do {
            let data = try JSONEncoder().encode(envelope)
            try session.send(data, toPeers: session.connectedPeers, with: .reliable)
        } catch {
            lastError = error.localizedDescription
        }
    }
}

extension MultipeerSyncService: MCSessionDelegate {
    nonisolated func session(
        _ session: MCSession,
        peer peerID: MCPeerID,
        didChange state: MCSessionState
    ) {
        Task { @MainActor in
            self.connectedPeers = session.connectedPeers.map(\.displayName)
        }
    }

    nonisolated func session(
        _ session: MCSession,
        didReceive data: Data,
        fromPeer peerID: MCPeerID
    ) {
        guard let envelope = try? JSONDecoder().decode(SyncEnvelope.self, from: data) else { return }
        Task { @MainActor in
            self.lastReceivedEnvelope = envelope
        }
    }

    nonisolated func session(
        _ session: MCSession,
        didReceive stream: InputStream,
        withName streamName: String,
        fromPeer peerID: MCPeerID
    ) {}

    nonisolated func session(
        _ session: MCSession,
        didStartReceivingResourceWithName resourceName: String,
        fromPeer peerID: MCPeerID,
        with progress: Progress
    ) {}

    nonisolated func session(
        _ session: MCSession,
        didFinishReceivingResourceWithName resourceName: String,
        fromPeer peerID: MCPeerID,
        at localURL: URL?,
        withError error: (any Error)?
    ) {}
}

extension MultipeerSyncService: MCNearbyServiceAdvertiserDelegate {
    nonisolated func advertiser(
        _ advertiser: MCNearbyServiceAdvertiser,
        didReceiveInvitationFromPeer peerID: MCPeerID,
        withContext context: Data?,
        invitationHandler: @escaping (Bool, MCSession?) -> Void
    ) {
        Task { @MainActor in
            invitationHandler(true, self.session)
        }
    }
}

extension MultipeerSyncService: MCNearbyServiceBrowserDelegate {
    nonisolated func browser(
        _ browser: MCNearbyServiceBrowser,
        foundPeer peerID: MCPeerID,
        withDiscoveryInfo info: [String: String]?
    ) {
        Task { @MainActor in
            // Only invite peers advertising the same crew id when known.
            if let crewId = self.crewId?.uuidString,
               let remote = info?["crew"],
               !remote.isEmpty,
               remote != crewId {
                return
            }
            guard let session = self.session else { return }
            browser.invitePeer(peerID, to: session, withContext: nil, timeout: 12)
        }
    }

    nonisolated func browser(_ browser: MCNearbyServiceBrowser, lostPeer peerID: MCPeerID) {}
}
