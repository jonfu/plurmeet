import Foundation
import CoreLocation
import Observation

@MainActor
@Observable
final class LocationService: NSObject {
    private let manager = CLLocationManager()

    var authorizationStatus: CLAuthorizationStatus = .notDetermined
    var lastSample: LocationSample?
    var lastError: String?
    var isUpdating = false

    var memberId: UUID = UUID()
    var desiredAccuracy: CLLocationAccuracy = kCLLocationAccuracyNearestTenMeters

    override init() {
        super.init()
        manager.delegate = self
        manager.desiredAccuracy = desiredAccuracy
        manager.distanceFilter = 15
        authorizationStatus = manager.authorizationStatus
    }

    func requestWhenInUse() {
        manager.requestWhenInUseAuthorization()
    }

    func start() {
        manager.desiredAccuracy = desiredAccuracy
        manager.startUpdatingLocation()
        isUpdating = true
    }

    func stop() {
        manager.stopUpdatingLocation()
        isUpdating = false
    }

    func applyDutyCycle(_ cycle: FestivalDutyCycle) {
        desiredAccuracy = cycle.locationDesiredAccuracy
        manager.desiredAccuracy = desiredAccuracy
    }
}

extension LocationService: CLLocationManagerDelegate {
    nonisolated func locationManagerDidChangeAuthorization(_ manager: CLLocationManager) {
        Task { @MainActor in
            self.authorizationStatus = manager.authorizationStatus
            if manager.authorizationStatus == .authorizedWhenInUse || manager.authorizationStatus == .authorizedAlways {
                // Caller decides when to start; auto-start after grant is convenient for demo.
                if self.isUpdating == false {
                    self.start()
                }
            }
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didUpdateLocations locations: [CLLocation]) {
        guard let location = locations.last else { return }
        Task { @MainActor in
            self.lastSample = LocationSample(
                id: UUID(),
                memberId: self.memberId,
                latitude: location.coordinate.latitude,
                longitude: location.coordinate.longitude,
                accuracy: location.horizontalAccuracy,
                recordedAt: location.timestamp,
                source: .gps
            )
            self.lastError = nil
        }
    }

    nonisolated func locationManager(_ manager: CLLocationManager, didFailWithError error: Error) {
        Task { @MainActor in
            self.lastError = error.localizedDescription
        }
    }
}
