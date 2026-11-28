import Foundation
import CoreBluetooth
import Observation

/// Dual-role BLE: advertise crew presence + scan peers; GATT for encrypted last-known exchange.
@MainActor
@Observable
final class BLEPresenceService: NSObject {
    static let lastKnownCharacteristicUUID = CBUUID(string: "A1B2C3D4-E5F6-7890-ABCD-EF1234567890")
    static let pingCharacteristicUUID = CBUUID(string: "A1B2C3D4-E5F6-7890-ABCD-EF1234567891")

    private var peripheralManager: CBPeripheralManager?
    private var centralManager: CBCentralManager?

    private var serviceUUID: CBUUID?
    private var dutyCycle: FestivalDutyCycle = .normal
    private var dutyTask: Task<Void, Never>?
    private var isAdvertisingBurst = false

    var isRunning = false
    var lastError: String?
    var seenPeerIDs: [UUID: PresenceEvent] = [:]
    var lastReceivedEnvelope: SyncEnvelope?
    var outboundEnvelope: SyncEnvelope?

    /// Maps ephemeral advertisement token → member (resolvable with crew key in a fuller impl).
    var ephemeralToMember: [String: UUID] = [:]

    private var connectedPeripherals: [UUID: CBPeripheral] = [:]
    private var material: CrewKeyMaterial?

    func configure(material: CrewKeyMaterial) {
        self.material = material
        self.serviceUUID = CBUUID(nsuuid: material.bleServiceUUID())
    }

    func start(dutyCycle: FestivalDutyCycle) {
        self.dutyCycle = dutyCycle
        if centralManager == nil {
            centralManager = CBCentralManager(delegate: self, queue: .main, options: [
                CBCentralManagerOptionRestoreIdentifierKey: "com.jonfu.plurmeet.central"
            ])
        }
        if peripheralManager == nil {
            peripheralManager = CBPeripheralManager(delegate: self, queue: .main, options: [
                CBPeripheralManagerOptionRestoreIdentifierKey: "com.jonfu.plurmeet.peripheral"
            ])
        }
        isRunning = true
        restartDutyCycle()
    }

    func stop() {
        isRunning = false
        dutyTask?.cancel()
        dutyTask = nil
        centralManager?.stopScan()
        peripheralManager?.stopAdvertising()
        isAdvertisingBurst = false
    }

    func setDutyCycle(_ cycle: FestivalDutyCycle) {
        dutyCycle = cycle
        if isRunning { restartDutyCycle() }
    }

    func updateOutboundLastKnown(_ envelope: SyncEnvelope?) {
        outboundEnvelope = envelope
        // Refresh GATT characteristic value on next subscribe / read.
    }

    private func restartDutyCycle() {
        dutyTask?.cancel()
        dutyTask = Task { [weak self] in
            while let self, self.isRunning, !Task.isCancelled {
                await self.advertiseBurst()
                try? await Task.sleep(nanoseconds: UInt64(self.dutyCycle.sleepSeconds * 1_000_000_000))
            }
        }
        startScanningIfReady()
    }

    private func advertiseBurst() async {
        guard let peripheralManager, peripheralManager.state == .poweredOn,
              let serviceUUID else { return }
        isAdvertisingBurst = true
        peripheralManager.startAdvertising([
            CBAdvertisementDataServiceUUIDsKey: [serviceUUID]
            // Note: local name is omitted — background peripheral ads cannot rely on it.
        ])
        try? await Task.sleep(nanoseconds: UInt64(dutyCycle.advertiseSeconds * 1_000_000_000))
        peripheralManager.stopAdvertising()
        isAdvertisingBurst = false
    }

    private func startScanningIfReady() {
        guard let centralManager, centralManager.state == .poweredOn,
              let serviceUUID else { return }
        centralManager.scanForPeripherals(
            withServices: [serviceUUID],
            options: [CBCentralManagerScanOptionAllowDuplicatesKey: true]
        )
    }

    private func installGATTService() {
        guard let peripheralManager, peripheralManager.state == .poweredOn,
              let serviceUUID else { return }
        let lastKnown = CBMutableCharacteristic(
            type: Self.lastKnownCharacteristicUUID,
            properties: [.read, .notify],
            value: nil,
            permissions: [.readable]
        )
        let ping = CBMutableCharacteristic(
            type: Self.pingCharacteristicUUID,
            properties: [.write],
            value: nil,
            permissions: [.writeable]
        )
        let service = CBMutableService(type: serviceUUID, primary: true)
        service.characteristics = [lastKnown, ping]
        peripheralManager.removeAllServices()
        peripheralManager.add(service)
    }
}

extension BLEPresenceService: CBCentralManagerDelegate {
    nonisolated func centralManagerDidUpdateState(_ central: CBCentralManager) {
        Task { @MainActor in
            if central.state == .poweredOn, self.isRunning {
                self.startScanningIfReady()
            } else if central.state == .unauthorized {
                self.lastError = "Bluetooth permission denied"
            }
        }
    }

    nonisolated func centralManager(
        _ central: CBCentralManager,
        didDiscover peripheral: CBPeripheral,
        advertisementData: [String: Any],
        rssi RSSI: NSNumber
    ) {
        Task { @MainActor in
            let id = peripheral.identifier
            self.seenPeerIDs[id] = PresenceEvent(
                id: UUID(),
                memberId: id, // Placeholder until ephemeral ID resolution is wired
                rssi: RSSI.intValue,
                seenAt: .now
            )
            if peripheral.state == .disconnected {
                peripheral.delegate = self
                self.connectedPeripherals[id] = peripheral
                central.connect(peripheral, options: nil)
            }
        }
    }

    nonisolated func centralManager(_ central: CBCentralManager, didConnect peripheral: CBPeripheral) {
        Task { @MainActor in
            guard let serviceUUID = self.serviceUUID else { return }
            peripheral.discoverServices([serviceUUID])
        }
    }

    nonisolated func centralManager(
        _ central: CBCentralManager,
        willRestoreState dict: [String: Any]
    ) {
        // State restoration hook for background BLE — presence continues when iOS allows.
    }
}

extension BLEPresenceService: CBPeripheralDelegate {
    nonisolated func peripheral(_ peripheral: CBPeripheral, didDiscoverServices error: Error?) {
        Task { @MainActor in
            guard let services = peripheral.services else { return }
            for service in services {
                peripheral.discoverCharacteristics(
                    [Self.lastKnownCharacteristicUUID, Self.pingCharacteristicUUID],
                    for: service
                )
            }
        }
    }

    nonisolated func peripheral(
        _ peripheral: CBPeripheral,
        didDiscoverCharacteristicsFor service: CBService,
        error: Error?
    ) {
        Task { @MainActor in
            for characteristic in service.characteristics ?? [] {
                if characteristic.uuid == Self.lastKnownCharacteristicUUID {
                    peripheral.readValue(for: characteristic)
                    peripheral.setNotifyValue(true, for: characteristic)
                }
            }
        }
    }

    nonisolated func peripheral(
        _ peripheral: CBPeripheral,
        didUpdateValueFor characteristic: CBCharacteristic,
        error: Error?
    ) {
        guard characteristic.uuid == Self.lastKnownCharacteristicUUID,
              let data = characteristic.value,
              let envelope = try? JSONDecoder().decode(SyncEnvelope.self, from: data) else { return }
        Task { @MainActor in
            self.lastReceivedEnvelope = envelope
        }
    }
}

extension BLEPresenceService: CBPeripheralManagerDelegate {
    nonisolated func peripheralManagerDidUpdateState(_ peripheral: CBPeripheralManager) {
        Task { @MainActor in
            if peripheral.state == .poweredOn, self.isRunning {
                self.installGATTService()
            }
        }
    }

    nonisolated func peripheralManager(
        _ peripheral: CBPeripheralManager,
        didReceiveRead request: CBATTRequest
    ) {
        Task { @MainActor in
            if request.characteristic.uuid == Self.lastKnownCharacteristicUUID {
                if let envelope = self.outboundEnvelope,
                   let data = try? JSONEncoder().encode(envelope),
                   request.offset <= data.count {
                    request.value = data.subdata(in: request.offset..<data.count)
                    peripheral.respond(to: request, withResult: .success)
                } else {
                    peripheral.respond(to: request, withResult: .unlikelyError)
                }
            } else {
                peripheral.respond(to: request, withResult: .requestNotSupported)
            }
        }
    }

    nonisolated func peripheralManager(
        _ peripheral: CBPeripheralManager,
        willRestoreState dict: [String: Any]
    ) {}
}
