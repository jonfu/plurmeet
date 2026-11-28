import SwiftUI

struct SettingsView: View {
    @Bindable var store: CrewSessionStore

    var body: some View {
        NavigationStack {
            Form {
                Section("Honesty") {
                    Text("Plurmeet cannot join Apple’s Find My Offline Finding network. That path requires an MFi-certified hardware accessory — not a software-only iPhone app.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }

                Section("Permissions declared") {
                    LabeledContent("Location", value: "When In Use")
                    LabeledContent("Bluetooth", value: "Central + Peripheral")
                    LabeledContent("Local Network", value: "Multipeer / Bonjour")
                    LabeledContent("Camera", value: "QR scan (stub)")
                }

                Section("Cloud sync") {
                    LabeledContent("Server URL") {
                        Text(store.syncClient.baseURL?.absoluteString ?? "TODO — not configured")
                            .foregroundStyle(.secondary)
                            .font(.footnote)
                    }
                    Text("Encrypted envelopes only. Server stores opaque blobs.")
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }

                Section("Privacy") {
                    Button("Clear local location history", role: .destructive) {
                        store.lastKnownByMember = [:]
                        store.presenceByMember = [:]
                    }
                    if store.crew != nil {
                        Button("Leave crew & wipe Keychain keys", role: .destructive) {
                            store.leaveCrew()
                        }
                    }
                }
            }
            .navigationTitle("Settings")
        }
    }
}
