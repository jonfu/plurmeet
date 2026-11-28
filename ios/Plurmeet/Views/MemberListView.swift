import SwiftUI

struct MemberListView: View {
    @Bindable var store: CrewSessionStore
    /// Tick so stale labels refresh without hiding age.
    @State private var now = Date.now

    var body: some View {
        NavigationStack {
            Group {
                if let crew = store.crew {
                    List {
                        Section {
                            ForEach(crew.members) { member in
                                MemberRow(
                                    member: member,
                                    presence: store.presenceStatus(for: member),
                                    sample: store.lastKnownByMember[member.id],
                                    now: now
                                )
                            }
                        } footer: {
                            Text("Location age is always shown when a fix is not live (older than 1 minute). Staleness is never hidden.")
                        }
                    }
                } else {
                    ContentUnavailableView(
                        "No crew yet",
                        systemImage: "person.3",
                        description: Text("Create or join a crew to see members.")
                    )
                }
            }
            .navigationTitle("Members")
            .onReceive(Timer.publish(every: 15, on: .main, in: .common).autoconnect()) { date in
                now = date
                store.pollRadios()
            }
        }
    }
}

private struct MemberRow: View {
    let member: Member
    let presence: MemberPresenceStatus
    let sample: LocationSample?
    let now: Date

    var body: some View {
        HStack(spacing: 12) {
            Circle()
                .fill(Color(hue: member.avatarHue, saturation: 0.55, brightness: 0.85))
                .frame(width: 36, height: 36)
                .overlay {
                    Text(String(member.displayName.prefix(1)))
                        .font(.subheadline.weight(.bold))
                        .foregroundStyle(.white)
                }
            VStack(alignment: .leading, spacing: 2) {
                HStack {
                    Text(member.displayName)
                        .font(.body.weight(.semibold))
                    if member.isSelf {
                        Text("You")
                            .font(.caption2.weight(.semibold))
                            .padding(.horizontal, 6)
                            .padding(.vertical, 2)
                            .background(Color.secondary.opacity(0.15))
                            .clipShape(Capsule())
                    }
                }
                // Presence line — for last-seen, includes “(x minutes ago)”.
                Text(presenceTitle)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)
                // Explicit location-age line so map + list stay honest.
                if let sample {
                    Text(StaleAgeFormatter.memberListAgeLine(lastKnownAt: sample.recordedAt, now: now))
                        .font(.caption)
                        .foregroundStyle(sample.isLive ? Color.secondary : Color.orange)
                } else if !member.isSelf {
                    Text("Location unknown")
                        .font(.caption)
                        .foregroundStyle(.tertiary)
                }
            }
            Spacer(minLength: 0)
        }
        .accessibilityElement(children: .combine)
        .accessibilityLabel(accessibilityLabel)
    }

    private var presenceTitle: String {
        switch presence {
        case .lastSeen(let date):
            return StaleAgeFormatter.memberListAgeLine(lastKnownAt: date, now: now)
        default:
            return presence.title
        }
    }

    private var accessibilityLabel: String {
        let age = StaleAgeFormatter.memberListAgeLine(lastKnownAt: sample?.recordedAt, now: now)
        return "\(member.displayName), \(presenceTitle), \(age)"
    }
}
