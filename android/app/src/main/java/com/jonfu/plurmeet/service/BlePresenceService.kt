package com.jonfu.plurmeet.service

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.ParcelUuid
import androidx.core.content.ContextCompat
import com.jonfu.plurmeet.model.FestivalDutyCycle
import com.jonfu.plurmeet.model.PresenceEvent
import com.jonfu.plurmeet.model.SyncEnvelope
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Dual-role BLE: advertise crew presence + scan peers; GATT for encrypted last-known exchange.
 *
 * Characteristic UUIDs match iOS `BLEPresenceService`:
 * - lastKnown: A1B2C3D4-E5F6-7890-ABCD-EF1234567890
 * - ping:      A1B2C3D4-E5F6-7890-ABCD-EF1234567891
 *
 * Service UUID is derived per-crew via [CrewKeyMaterial.bleServiceUuid].
 *
 * ## iOS / Android BLE differences (documented)
 *
 * 1. **Background advertising:** iOS strips local name and may overflow service UUIDs;
 *    Android can keep service UUID in the primary AD when space allows, but OEM power
 *    policies still duty-cycle / kill background ads. Both sides use burst duty cycles.
 * 2. **GATT MTU:** Android often negotiates higher MTU; iOS may stay near 185. Envelopes
 *    should stay well under ~180 bytes ciphertext or use chunking (v1: single-read).
 * 3. **Peripheral identity:** iOS `CBPeripheral.identifier` is per-device-install;
 *    Android uses public/random BD_ADDR that may rotate (privacy). Ephemeral ID → member
 *    resolution is still a scaffold TODO on both platforms.
 * 4. **State restoration:** iOS has CB restore identifiers; Android has no direct
 *    equivalent — Festival Mode must re-start radios when the process returns.
 * 5. **No Multipeer on Android** — BLE GATT is the cross-platform envelope path.
 */
class BlePresenceService(private val context: Context) {
    companion object {
        val LAST_KNOWN_CHARACTERISTIC_UUID: UUID =
            UUID.fromString("A1B2C3D4-E5F6-7890-ABCD-EF1234567890")
        val PING_CHARACTERISTIC_UUID: UUID =
            UUID.fromString("A1B2C3D4-E5F6-7890-ABCD-EF1234567891")
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val bluetoothManager =
        context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager
    private val adapter: BluetoothAdapter? get() = bluetoothManager.adapter

    private var serviceUuid: UUID? = null
    private var dutyCycle: FestivalDutyCycle = FestivalDutyCycle.Normal
    private var dutyJob: Job? = null
    private var isAdvertisingBurst = false

    private var gattServer: BluetoothGattServer? = null
    private var lastKnownCharacteristic: BluetoothGattCharacteristic? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var scanner: BluetoothLeScanner? = null

    private val connectedGatt = ConcurrentHashMap<String, BluetoothGatt>()

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _lastError = MutableStateFlow<String?>(null)
    val lastError: StateFlow<String?> = _lastError.asStateFlow()

    private val _seenPeers = MutableStateFlow<Map<String, PresenceEvent>>(emptyMap())
    val seenPeers: StateFlow<Map<String, PresenceEvent>> = _seenPeers.asStateFlow()

    private val _lastReceivedEnvelope = MutableStateFlow<SyncEnvelope?>(null)
    val lastReceivedEnvelope: StateFlow<SyncEnvelope?> = _lastReceivedEnvelope.asStateFlow()

    @Volatile
    var outboundEnvelope: SyncEnvelope? = null

    fun configure(material: CrewKeyMaterial) {
        serviceUuid = material.bleServiceUuid()
    }

    fun start(dutyCycle: FestivalDutyCycle) {
        this.dutyCycle = dutyCycle
        if (!hasBlePermissions()) {
            _lastError.value = "Bluetooth permissions denied"
            return
        }
        if (adapter?.isEnabled != true) {
            _lastError.value = "Bluetooth is off"
            return
        }
        advertiser = adapter?.bluetoothLeAdvertiser
        scanner = adapter?.bluetoothLeScanner
        installGattServer()
        _isRunning.value = true
        restartDutyCycle()
        startScanningIfReady()
    }

    fun stop() {
        _isRunning.value = false
        dutyJob?.cancel()
        dutyJob = null
        stopAdvertisingQuietly()
        stopScanningQuietly()
        connectedGatt.values.forEach { runCatching { it.close() } }
        connectedGatt.clear()
        runCatching { gattServer?.close() }
        gattServer = null
        isAdvertisingBurst = false
    }

    fun setDutyCycle(cycle: FestivalDutyCycle) {
        dutyCycle = cycle
        if (_isRunning.value) restartDutyCycle()
    }

    fun updateOutboundLastKnown(envelope: SyncEnvelope?) {
        outboundEnvelope = envelope
        // Value is served on next GATT read / notify subscribers.
        notifySubscribersIfPossible()
    }

    fun consumeLastReceivedEnvelope(): SyncEnvelope? {
        val env = _lastReceivedEnvelope.value
        _lastReceivedEnvelope.value = null
        return env
    }

    private fun restartDutyCycle() {
        dutyJob?.cancel()
        dutyJob = scope.launch {
            while (isActive && _isRunning.value) {
                advertiseBurst()
                delay((dutyCycle.sleepSeconds * 1000).toLong())
            }
        }
        startScanningIfReady()
    }

    @SuppressLint("MissingPermission")
    private suspend fun advertiseBurst() {
        val adv = advertiser ?: return
        val uuid = serviceUuid ?: return
        if (!hasBlePermissions()) return
        isAdvertisingBurst = true
        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY)
            .setTxPowerLevel(AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM)
            .setConnectable(true)
            .setTimeout(0)
            .build()
        val data = AdvertiseData.Builder()
            .setIncludeDeviceName(false) // Match iOS: no local name in ads
            .addServiceUuid(ParcelUuid(uuid))
            .build()
        try {
            adv.startAdvertising(settings, data, advertiseCallback)
        } catch (e: Exception) {
            _lastError.value = e.message
        }
        delay((dutyCycle.advertiseSeconds * 1000).toLong())
        stopAdvertisingQuietly()
        isAdvertisingBurst = false
    }

    private val advertiseCallback = object : AdvertiseCallback() {
        override fun onStartFailure(errorCode: Int) {
            _lastError.value = "Advertise failed: $errorCode"
        }
    }

    @SuppressLint("MissingPermission")
    private fun startScanningIfReady() {
        val sc = scanner ?: return
        val uuid = serviceUuid ?: return
        if (!_isRunning.value || !hasBlePermissions()) return
        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(uuid))
            .build()
        val settings = ScanSettings.Builder()
            .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
            .setReportDelay(0)
            .build()
        try {
            sc.startScan(listOf(filter), settings, scanCallback)
        } catch (e: Exception) {
            _lastError.value = e.message
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val rssi = result.rssi
            val event = PresenceEvent(
                memberId = address, // Placeholder until ephemeral ID resolution
                rssi = rssi,
                seenAtEpochMs = System.currentTimeMillis(),
            )
            _seenPeers.value = _seenPeers.value + (address to event)
            if (!connectedGatt.containsKey(address) && hasBlePermissions()) {
                try {
                    val gatt = device.connectGatt(
                        context,
                        false,
                        gattCallback,
                        BluetoothDevice.TRANSPORT_LE,
                    )
                    connectedGatt[address] = gatt
                } catch (e: Exception) {
                    _lastError.value = e.message
                }
            }
        }

        override fun onScanFailed(errorCode: Int) {
            _lastError.value = "Scan failed: $errorCode"
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                val uuid = serviceUuid ?: return
                if (hasBlePermissions()) {
                    gatt.discoverServices()
                }
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                connectedGatt.remove(gatt.device.address)
                runCatching { gatt.close() }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            val uuid = serviceUuid ?: return
            val service = gatt.getService(uuid) ?: return
            val characteristic = service.getCharacteristic(LAST_KNOWN_CHARACTERISTIC_UUID) ?: return
            if (hasBlePermissions()) {
                gatt.readCharacteristic(characteristic)
                gatt.setCharacteristicNotification(characteristic, true)
            }
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int,
        ) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            if (characteristic.uuid != LAST_KNOWN_CHARACTERISTIC_UUID) return
            @Suppress("DEPRECATION")
            val data = characteristic.value ?: return
            parseEnvelope(data)
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int,
        ) {
            if (status != BluetoothGatt.GATT_SUCCESS) return
            if (characteristic.uuid != LAST_KNOWN_CHARACTERISTIC_UUID) return
            parseEnvelope(value)
        }

        @Deprecated("Deprecated in Java")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
        ) {
            if (characteristic.uuid != LAST_KNOWN_CHARACTERISTIC_UUID) return
            @Suppress("DEPRECATION")
            val data = characteristic.value ?: return
            parseEnvelope(data)
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
        ) {
            if (characteristic.uuid != LAST_KNOWN_CHARACTERISTIC_UUID) return
            parseEnvelope(value)
        }
    }

    private fun parseEnvelope(data: ByteArray) {
        runCatching {
            json.decodeFromString<SyncEnvelope>(data.toString(Charsets.UTF_8))
        }.onSuccess { env ->
            _lastReceivedEnvelope.value = env
        }
    }

    @SuppressLint("MissingPermission")
    private fun installGattServer() {
        if (!hasBlePermissions()) return
        val uuid = serviceUuid ?: return
        runCatching { gattServer?.close() }
        gattServer = bluetoothManager.openGattServer(context, gattServerCallback)
        val service = BluetoothGattService(uuid, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        @Suppress("DEPRECATION")
        val lastKnown = BluetoothGattCharacteristic(
            LAST_KNOWN_CHARACTERISTIC_UUID,
            BluetoothGattCharacteristic.PROPERTY_READ or BluetoothGattCharacteristic.PROPERTY_NOTIFY,
            BluetoothGattCharacteristic.PERMISSION_READ,
        )
        @Suppress("DEPRECATION")
        val ping = BluetoothGattCharacteristic(
            PING_CHARACTERISTIC_UUID,
            BluetoothGattCharacteristic.PROPERTY_WRITE,
            BluetoothGattCharacteristic.PERMISSION_WRITE,
        )
        service.addCharacteristic(lastKnown)
        service.addCharacteristic(ping)
        lastKnownCharacteristic = lastKnown
        gattServer?.addService(service)
    }

    private val gattServerCallback = object : BluetoothGattServerCallback() {
        @SuppressLint("MissingPermission")
        override fun onCharacteristicReadRequest(
            device: BluetoothDevice,
            requestId: Int,
            offset: Int,
            characteristic: BluetoothGattCharacteristic,
        ) {
            if (characteristic.uuid != LAST_KNOWN_CHARACTERISTIC_UUID) {
                gattServer?.sendResponse(
                    device, requestId, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED, offset, null
                )
                return
            }
            val envelope = outboundEnvelope
            if (envelope == null) {
                gattServer?.sendResponse(
                    device, requestId, BluetoothGatt.GATT_FAILURE, offset, null
                )
                return
            }
            val data = json.encodeToString(envelope).toByteArray(Charsets.UTF_8)
            if (offset > data.size) {
                gattServer?.sendResponse(
                    device, requestId, BluetoothGatt.GATT_INVALID_OFFSET, offset, null
                )
                return
            }
            val slice = data.copyOfRange(offset, data.size)
            gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, slice)
        }

        @SuppressLint("MissingPermission")
        override fun onCharacteristicWriteRequest(
            device: BluetoothDevice,
            requestId: Int,
            characteristic: BluetoothGattCharacteristic,
            preparedWrite: Boolean,
            responseNeeded: Boolean,
            offset: Int,
            value: ByteArray?,
        ) {
            if (characteristic.uuid == PING_CHARACTERISTIC_UUID) {
                // Ping received — presence already tracked via scan.
                if (responseNeeded) {
                    gattServer?.sendResponse(
                        device, requestId, BluetoothGatt.GATT_SUCCESS, offset, value
                    )
                }
            } else if (responseNeeded) {
                gattServer?.sendResponse(
                    device, requestId, BluetoothGatt.GATT_REQUEST_NOT_SUPPORTED, offset, null
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun notifySubscribersIfPossible() {
        // Scaffold: full CCCD notify bookkeeping deferred; centrals re-read on connect.
    }

    @SuppressLint("MissingPermission")
    private fun stopAdvertisingQuietly() {
        runCatching {
            if (hasBlePermissions()) advertiser?.stopAdvertising(advertiseCallback)
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopScanningQuietly() {
        runCatching {
            if (hasBlePermissions()) scanner?.stopScan(scanCallback)
        }
    }

    private fun hasBlePermissions(): Boolean {
        val needed = buildList {
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                add(Manifest.permission.BLUETOOTH_SCAN)
                add(Manifest.permission.BLUETOOTH_CONNECT)
                add(Manifest.permission.BLUETOOTH_ADVERTISE)
            } else {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
            }
        }
        return needed.all {
            ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
        }
    }
}
