import Foundation

/// Battery vs discovery tradeoff for on-site Festival Mode.
enum FestivalDutyCycle: String, CaseIterable, Identifiable, Codable, Sendable {
    case saver
    case normal
    case high

    var id: String { rawValue }

    var title: String {
        switch self {
        case .saver: return "Saver"
        case .normal: return "Normal"
        case .high: return "High"
        }
    }

    var subtitle: String {
        switch self {
        case .saver: return "Advertise ~2s / sleep ~8s — best battery"
        case .normal: return "Advertise ~3s / sleep ~5s — balanced"
        case .high: return "Near-continuous discovery — drains faster"
        }
    }

    /// Advertise window in seconds.
    var advertiseSeconds: TimeInterval {
        switch self {
        case .saver: return 2
        case .normal: return 3
        case .high: return 5
        }
    }

    /// Sleep between advertise bursts.
    var sleepSeconds: TimeInterval {
        switch self {
        case .saver: return 8
        case .normal: return 5
        case .high: return 1
        }
    }

    var locationDesiredAccuracy: Double {
        switch self {
        case .saver: return 50
        case .normal: return 25
        case .high: return 10
        }
    }
}

enum NetworkStatus: String, Sendable {
    case onlineSync = "Online sync"
    case offlineLocal = "Offline local"
    case searchingNearby = "Searching nearby"
}
