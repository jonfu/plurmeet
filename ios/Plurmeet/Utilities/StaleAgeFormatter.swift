import Foundation

/// Formats last-known location age for map pins and member lists.
/// Locations older than 1 minute (or otherwise not live) MUST show staleness —
/// never hide it.
enum StaleAgeFormatter {
    /// Threshold: fixes newer than this are treated as live.
    static let liveThreshold: TimeInterval = 60

    static func isLive(_ date: Date, now: Date = .now) -> Bool {
        now.timeIntervalSince(date) < liveThreshold
    }

    /// Short label for annotations / rows.
    /// - Live: `"Live"`
    /// - Stale: `"(1 minute ago)"` / `"(12 minutes ago)"` / hours / days as needed
    static func label(for date: Date, now: Date = .now) -> String {
        let age = max(0, now.timeIntervalSince(date))
        if age < liveThreshold {
            return "Live"
        }
        return "(\(relativePhrase(age: age)) ago)"
    }

    /// Map callout / accessibility title suffix, e.g. `"Alex (3 minutes ago)"`.
    static func annotatedName(_ name: String, lastKnownAt: Date?, now: Date = .now) -> String {
        guard let lastKnownAt else {
            return "\(name) (unknown)"
        }
        if isLive(lastKnownAt, now: now) {
            return "\(name) (Live)"
        }
        return "\(name) \(label(for: lastKnownAt, now: now))"
    }

    /// Member-list secondary line focused on location age.
    static func memberListAgeLine(lastKnownAt: Date?, now: Date = .now) -> String {
        guard let lastKnownAt else {
            return "Location unknown"
        }
        if isLive(lastKnownAt, now: now) {
            return "Location live"
        }
        return "Last known \(label(for: lastKnownAt, now: now))"
    }

    private static func relativePhrase(age: TimeInterval) -> String {
        let minutes = Int(age / 60)
        if minutes < 60 {
            let m = max(1, minutes)
            return m == 1 ? "1 minute" : "\(m) minutes"
        }
        let hours = minutes / 60
        if hours < 48 {
            return hours == 1 ? "1 hour" : "\(hours) hours"
        }
        let days = hours / 24
        return days == 1 ? "1 day" : "\(days) days"
    }
}
