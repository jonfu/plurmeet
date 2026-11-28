import SwiftUI

struct FestivalModeView: View {
    @Bindable var store: CrewSessionStore

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    HStack {
                        VStack(alignment: .leading, spacing: 4) {
                            Text(store.networkStatus.rawValue)
                                .font(.title3.weight(.semibold))
                            Text(store.festivalModeActive ? "Radios active" : "Radios idle")
                                .foregroundStyle(.secondary)
                        }
                        Spacer()
                        Toggle("Festival Mode", isOn: Binding(
                            get: { store.festivalModeActive },
                            set: { on in
                                if on { store.startFestivalMode() } else { store.stopFestivalMode() }
                            }
                        ))
                        .labelsHidden()
                    }
                } footer: {
                    Text("Nearby presence uses Bluetooth LE. Multipeer sync is foreground-only. Last-known pins always show age when older than 1 minute.")
                }

                Section("Duty cycle") {
                    Picker("Discovery", selection: Binding(
                        get: { store.dutyCycle },
                        set: { store.setDutyCycle($0) }
                    )) {
                        ForEach(FestivalDutyCycle.allCases) { cycle in
                            Text(cycle.title).tag(cycle)
                        }
                    }
                    .pickerStyle(.segmented)
                    Text(store.dutyCycle.subtitle)
                        .font(.footnote)
                        .foregroundStyle(.secondary)
                }

                Section("Actions") {
                    Button("Publish my last-known now") {
                        Task { await store.publishSelfLocation() }
                    }
                    .disabled(store.crew == nil)
                    Button("Seed demo stale peer (12 min)") {
                        store.seedDemoStalePeer(minutesAgo: 12)
                    }
                    .disabled(store.crew == nil)
                }

                if let crew = store.crew {
                    Section("Meet-up") {
                        ForEach(crew.meetPoints) { point in
                            Button {
                                Task { await store.goToMeetPoint(point) }
                            } label: {
                                VStack(alignment: .leading) {
                                    Text(point.name)
                                    if let note = point.note {
                                        Text(note).font(.caption).foregroundStyle(.secondary)
                                    }
                                }
                            }
                        }
                    }
                }

                Section("Peers") {
                    LabeledContent("BLE sightings", value: "\(store.ble.seenPeerIDs.count)")
                    LabeledContent("Multipeer", value: store.multipeer.connectedPeers.isEmpty
                        ? "None"
                        : store.multipeer.connectedPeers.joined(separator: ", "))
                }

                if let status = store.statusMessage {
                    Section {
                        Text(status).font(.footnote).foregroundStyle(.secondary)
                    }
                }
            }
            .navigationTitle("Festival")
            .onReceive(Timer.publish(every: 10, on: .main, in: .common).autoconnect()) { _ in
                store.pollRadios()
                store.ingestLocalLocationIfNeeded()
            }
        }
    }
}
