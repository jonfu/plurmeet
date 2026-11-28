import SwiftUI
import MapKit

struct CrewMapView: View {
    @Bindable var store: CrewSessionStore
    @State private var position: MapCameraPosition = .automatic
    @State private var now = Date.now

    var body: some View {
        NavigationStack {
            Map(position: $position) {
                if let crew = store.crew {
                    ForEach(crew.meetPoints) { point in
                        Annotation(point.name, coordinate: point.coordinate, anchor: .bottom) {
                            VStack(spacing: 2) {
                                Image(systemName: "flag.fill")
                                    .foregroundStyle(.white)
                                    .padding(8)
                                    .background(Color.indigo)
                                    .clipShape(Circle())
                                Text(point.name)
                                    .font(.caption2.weight(.semibold))
                                    .padding(.horizontal, 6)
                                    .padding(.vertical, 2)
                                    .background(.thinMaterial)
                                    .clipShape(Capsule())
                            }
                        }
                    }

                    ForEach(crew.members) { member in
                        if let sample = store.lastKnownByMember[member.id] {
                            let title = StaleAgeFormatter.annotatedName(
                                member.isSelf ? "You" : member.displayName,
                                lastKnownAt: sample.recordedAt,
                                now: now
                            )
                            Annotation(title, coordinate: sample.coordinate, anchor: .bottom) {
                                MemberMapPin(
                                    name: member.isSelf ? "You" : member.displayName,
                                    hue: member.avatarHue,
                                    recordedAt: sample.recordedAt,
                                    isSelf: member.isSelf,
                                    now: now
                                )
                            }
                        }
                    }
                }
            }
            .mapStyle(.standard(elevation: .realistic))
            .safeAreaInset(edge: .bottom) {
                legend
            }
            .navigationTitle("Map")
            .toolbar {
                ToolbarItem(placement: .primaryAction) {
                    Button("Recenter") {
                        if let sample = store.lastKnownByMember[store.selfMemberId] {
                            position = .region(
                                MKCoordinateRegion(
                                    center: sample.coordinate,
                                    span: MKCoordinateSpan(latitudeDelta: 0.01, longitudeDelta: 0.01)
                                )
                            )
                        }
                    }
                }
            }
            .onAppear {
                store.pollRadios()
                store.ingestLocalLocationIfNeeded()
            }
            .onReceive(Timer.publish(every: 15, on: .main, in: .common).autoconnect()) { date in
                now = date
                store.pollRadios()
                store.ingestLocalLocationIfNeeded()
            }
        }
    }

    private var legend: some View {
        VStack(alignment: .leading, spacing: 6) {
            Text("Pins show last-known with age. Older than 1 minute → “(x minutes ago)”. Never hidden.")
                .font(.caption)
                .foregroundStyle(.secondary)
            if let crew = store.crew {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack {
                        ForEach(crew.meetPoints) { point in
                            Button(point.name) {
                                Task { await store.goToMeetPoint(point) }
                            }
                            .buttonStyle(.bordered)
                        }
                    }
                }
            }
        }
        .padding()
        .frame(maxWidth: .infinity, alignment: .leading)
        .background(.ultraThinMaterial)
    }
}

/// Map pin that always surfaces staleness for non-live fixes.
struct MemberMapPin: View {
    let name: String
    let hue: Double
    let recordedAt: Date
    let isSelf: Bool
    let now: Date

    var body: some View {
        VStack(spacing: 2) {
            Image(systemName: isSelf ? "location.fill" : "person.fill")
                .foregroundStyle(.white)
                .padding(8)
                .background(Color(hue: hue, saturation: 0.65, brightness: isLive ? 0.75 : 0.45))
                .clipShape(Circle())
                .overlay {
                    Circle().strokeBorder(isLive ? Color.clear : Color.orange, lineWidth: 2)
                }
            Text(labelText)
                .font(.caption2.weight(.semibold))
                .multilineTextAlignment(.center)
                .padding(.horizontal, 6)
                .padding(.vertical, 3)
                .background(.thinMaterial)
                .clipShape(RoundedRectangle(cornerRadius: 6, style: .continuous))
        }
        .accessibilityLabel(StaleAgeFormatter.annotatedName(name, lastKnownAt: recordedAt, now: now))
    }

    private var isLive: Bool {
        StaleAgeFormatter.isLive(recordedAt, now: now)
    }

    private var labelText: String {
        if isLive {
            return "\(name) (Live)"
        }
        // Required copy: “(x minute ago)” / “(x minutes ago)”
        return "\(name) \(StaleAgeFormatter.label(for: recordedAt, now: now))"
    }
}
