import SwiftUI

struct CrewJoinView: View {
    @Bindable var store: CrewSessionStore
    @State private var crewName = "Weekend Crew"
    @State private var joinCode = ""
    @State private var showScanner = false

    var body: some View {
        NavigationStack {
            Form {
                Section("You") {
                    TextField("Display name", text: $store.displayName)
                }

                if let crew = store.crew {
                    Section("Current crew") {
                        LabeledContent("Name", value: crew.name)
                        LabeledContent("Code", value: crew.sessionCode)
                        LabeledContent("Expires", value: crew.expiresAt.formatted(date: .abbreviated, time: .shortened))
                        QRCodeDisplayView(payload: "plurmeet://join/\(crew.sessionCode)")
                        Button("Leave crew", role: .destructive) {
                            store.leaveCrew()
                        }
                    }
                } else {
                    Section("Create") {
                        TextField("Crew name", text: $crewName)
                        Button("Create crew + session code") {
                            store.createCrew(name: crewName)
                        }
                    }
                    Section("Join") {
                        TextField("Session code", text: $joinCode)
                            .textInputAutocapitalization(.characters)
                            .autocorrectionDisabled()
                        Button("Join with code") {
                            let code = joinCode.trimmingCharacters(in: .whitespacesAndNewlines)
                            guard !code.isEmpty else { return }
                            store.joinCrew(sessionCode: code)
                        }
                        Button("Scan QR (stub)") {
                            showScanner = true
                        }
                    }
                }

                if let status = store.statusMessage {
                    Section {
                        Text(status)
                            .font(.footnote)
                            .foregroundStyle(.secondary)
                    }
                }
            }
            .navigationTitle("Crew")
            .sheet(isPresented: $showScanner) {
                NavigationStack {
                    QRScanStubView { code in
                        store.joinCrew(sessionCode: code)
                        showScanner = false
                    }
                    .navigationTitle("Scan")
                    .toolbar {
                        ToolbarItem(placement: .cancellationAction) {
                            Button("Close") { showScanner = false }
                        }
                    }
                }
            }
        }
    }
}
