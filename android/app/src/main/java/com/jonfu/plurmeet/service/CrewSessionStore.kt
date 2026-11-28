package com.jonfu.plurmeet.service

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.jonfu.plurmeet.model.AppleDate
import com.jonfu.plurmeet.model.Crew
import com.jonfu.plurmeet.model.FestivalDutyCycle
import com.jonfu.plurmeet.model.LocationSample
import com.jonfu.plurmeet.model.MeetPoint
import com.jonfu.plurmeet.model.Member
import com.jonfu.plurmeet.model.MemberPresenceStatus
import com.jonfu.plurmeet.model.NetworkStatus
import com.jonfu.plurmeet.model.PresenceEvent
import com.jonfu.plurmeet.model.SyncEnvelope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID
import kotlin.random.Random

/** Central session state: crew bootstrap, last-known samples, festival radios, sync. */
class CrewSessionStore(app: Application) : AndroidViewModel(app) {
    private val keyStore = SecureKeyStore(app)

    private val _crew = MutableStateFlow<Crew?>(null)
    val crew: StateFlow<Crew?> = _crew.asStateFlow()

    private val _keyMaterial = MutableStateFlow<CrewKeyMaterial?>(null)
    val keyMaterial: StateFlow<CrewKeyMaterial?> = _keyMaterial.asStateFlow()

    private val _selfMemberId = MutableStateFlow(UUID.randomUUID().toString().uppercase())
    val selfMemberId: StateFlow<String> = _selfMemberId.asStateFlow()

    private val _displayName = MutableStateFlow("You")
    val displayName: StateFlow<String> = _displayName.asStateFlow()

    private val _lastKnownByMember = MutableStateFlow<Map<String, LocationSample>>(emptyMap())
    val lastKnownByMember: StateFlow<Map<String, LocationSample>> = _lastKnownByMember.asStateFlow()

    private val _presenceByMember = MutableStateFlow<Map<String, PresenceEvent>>(emptyMap())
    val presenceByMember: StateFlow<Map<String, PresenceEvent>> = _presenceByMember.asStateFlow()

    private val _networkStatus = MutableStateFlow(NetworkStatus.OfflineLocal)
    val networkStatus: StateFlow<NetworkStatus> = _networkStatus.asStateFlow()

    private val _dutyCycle = MutableStateFlow(FestivalDutyCycle.Normal)
    val dutyCycle: StateFlow<FestivalDutyCycle> = _dutyCycle.asStateFlow()

    private val _festivalModeActive = MutableStateFlow(false)
    val festivalModeActive: StateFlow<Boolean> = _festivalModeActive.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val syncClient = SyncClient()
    val location = LocationService(app)
    val ble = BlePresenceService(app)

    fun setDisplayName(name: String) {
        _displayName.value = name
    }

    // MARK: - Crew bootstrap

    fun createCrew(name: String, hoursUntilExpiry: Double = 72.0) {
        val crewId = UUID.randomUUID().toString().uppercase()
        val code = makeSessionCode()
        val selfMember = Member(
            id = _selfMemberId.value,
            displayName = _displayName.value,
            isSelf = true,
            role = Member.Role.host,
            avatarHue = Random.nextFloat(),
        )
        val newCrew = Crew(
            id = crewId,
            name = name,
            sessionCode = code,
            createdAtEpochMs = System.currentTimeMillis(),
            expiresAtEpochMs = System.currentTimeMillis() + (hoursUntilExpiry * 3_600_000).toLong(),
            meetPoints = defaultMeetPoints(),
            members = listOf(selfMember),
        )
        val material = CrewKeyMaterial.generate(crewId)
        keyStore.save(material)
        _crew.value = newCrew
        _keyMaterial.value = material
        _statusMessage.value = "Crew created — share $code"
    }

    fun joinCrew(sessionCode: String, crewName: String = "Festival Crew") {
        // v1 stub: local join without server. Real join will fetch key material via thin sync / QR.
        val crewId = UUID.randomUUID().toString().uppercase()
        val material = CrewKeyMaterial.generate(crewId)
        keyStore.save(material)
        val selfMember = Member(
            id = _selfMemberId.value,
            displayName = _displayName.value,
            isSelf = true,
            role = Member.Role.member,
            avatarHue = Random.nextFloat(),
        )
        val host = Member(
            id = UUID.randomUUID().toString().uppercase(),
            displayName = "Host",
            isSelf = false,
            role = Member.Role.host,
            avatarHue = 0.55f,
        )
        _crew.value = Crew(
            id = crewId,
            name = crewName,
            sessionCode = sessionCode.uppercase(),
            createdAtEpochMs = System.currentTimeMillis(),
            expiresAtEpochMs = System.currentTimeMillis() + 72L * 3_600_000,
            meetPoints = defaultMeetPoints(),
            members = listOf(host, selfMember),
        )
        _keyMaterial.value = material
        _statusMessage.value =
            "Joined crew ${sessionCode.uppercase()} (local stub — exchange keys via QR in a fuller build)"
    }

    fun leaveCrew() {
        stopFestivalMode()
        _crew.value?.id?.let { keyStore.delete(it) }
        _crew.value = null
        _keyMaterial.value = null
        _lastKnownByMember.value = emptyMap()
        _presenceByMember.value = emptyMap()
    }

    // MARK: - Festival mode

    fun startFestivalMode() {
        val material = _keyMaterial.value
        val crew = _crew.value
        if (material == null || crew == null) {
            _statusMessage.value = "Join or create a crew first"
            return
        }
        _festivalModeActive.value = true
        location.memberId = _selfMemberId.value
        location.applyDutyCycle(_dutyCycle.value)
        location.start()

        ble.configure(material)
        ble.start(_dutyCycle.value)

        _networkStatus.value = NetworkStatus.SearchingNearby
        _statusMessage.value = "Festival Mode on (${_dutyCycle.value.title})"
        ingestLocalLocationIfNeeded()
        viewModelScope.launch { publishSelfLocation() }
    }

    fun stopFestivalMode() {
        _festivalModeActive.value = false
        location.stop()
        ble.stop()
        _networkStatus.value = NetworkStatus.OfflineLocal
    }

    fun setDutyCycle(cycle: FestivalDutyCycle) {
        _dutyCycle.value = cycle
        location.applyDutyCycle(cycle)
        ble.setDutyCycle(cycle)
        if (_festivalModeActive.value) {
            _statusMessage.value = "Duty cycle → ${cycle.title}"
        }
    }

    // MARK: - Location + envelopes

    fun ingestLocalLocationIfNeeded() {
        val sample = location.lastSample.value ?: return
        _lastKnownByMember.update { it + (_selfMemberId.value to sample) }
    }

    suspend fun publishSelfLocation() {
        ingestLocalLocationIfNeeded()
        val sample = _lastKnownByMember.value[_selfMemberId.value] ?: return
        val material = _keyMaterial.value ?: return
        try {
            val payload = CrewCrypto.LocationPayload(
                memberId = sample.memberId.uppercase(),
                latitude = sample.latitude,
                longitude = sample.longitude,
                accuracy = sample.accuracy,
                recordedAt = AppleDate.epochMsToReferenceSeconds(sample.recordedAtEpochMs),
                displayName = _displayName.value,
            )
            val envelope = CrewCrypto.sealLocation(payload, material)
            ble.updateOutboundLastKnown(envelope)
            try {
                syncClient.upload(envelope)
                _networkStatus.value = NetworkStatus.OnlineSync
            } catch (_: SyncClient.SyncError.ServerUrlNotConfigured) {
                // Expected in v1 scaffold.
            } catch (e: Exception) {
                _statusMessage.value = "Peer radios OK; cloud sync: ${e.message}"
            }
        } catch (e: Exception) {
            _statusMessage.value = "Encrypt failed: ${e.message}"
        }
    }

    fun ingestPeerEnvelope(envelope: SyncEnvelope) {
        val material = _keyMaterial.value ?: return
        try {
            val payload = CrewCrypto.openLocation(envelope, material)
            val sample = LocationSample(
                id = UUID.randomUUID().toString().uppercase(),
                memberId = payload.memberId.uppercase(),
                latitude = payload.latitude,
                longitude = payload.longitude,
                accuracy = payload.accuracy,
                recordedAtEpochMs = AppleDate.referenceSecondsToEpochMs(payload.recordedAt),
                source = LocationSample.Source.peer,
            )
            _lastKnownByMember.update { it + (sample.memberId to sample) }
            _crew.update { current ->
                if (current == null) return@update null
                if (current.members.any { it.id.equals(payload.memberId, ignoreCase = true) }) {
                    current
                } else {
                    current.copy(
                        members = current.members + Member(
                            id = payload.memberId.uppercase(),
                            displayName = payload.displayName,
                            isSelf = false,
                            role = Member.Role.member,
                            avatarHue = Random.nextFloat(),
                        )
                    )
                }
            }
        } catch (_: Exception) {
            _statusMessage.value = "Could not decrypt peer envelope"
        }
    }

    fun pollRadios() {
        ingestLocalLocationIfNeeded()
        ble.consumeLastReceivedEnvelope()?.let { ingestPeerEnvelope(it) }
        val peers = ble.seenPeers.value
        if (peers.isNotEmpty()) {
            _presenceByMember.update { current ->
                current + peers.mapValues { it.value }
            }
            if (_networkStatus.value != NetworkStatus.OnlineSync) {
                _networkStatus.value = NetworkStatus.SearchingNearby
            }
        }
    }

    fun presenceStatus(forMember: Member): MemberPresenceStatus {
        if (forMember.isSelf) return MemberPresenceStatus.Here
        val presence = _presenceByMember.value[forMember.id]
            ?: _presenceByMember.value.entries.firstOrNull {
                it.value.memberId.equals(forMember.id, ignoreCase = true)
            }?.value
        if (presence != null &&
            System.currentTimeMillis() - presence.seenAtEpochMs < 30_000
        ) {
            return MemberPresenceStatus.Nearby(presence.proximityBucket)
        }
        val sample = _lastKnownByMember.value[forMember.id]
            ?: _lastKnownByMember.value.entries.firstOrNull {
                it.key.equals(forMember.id, ignoreCase = true)
            }?.value
        if (sample != null) return MemberPresenceStatus.LastSeen(sample.recordedAtEpochMs)
        return MemberPresenceStatus.Unknown
    }

    fun goToMeetPoint(point: MeetPoint) {
        _statusMessage.value = "Heading to ${point.name} — broadcasting intent"
        viewModelScope.launch { publishSelfLocation() }
    }

    fun clearLocationHistory() {
        _lastKnownByMember.value = emptyMap()
        _presenceByMember.value = emptyMap()
    }

    /** Seed a stale peer pin so Map/list demos show “(x minutes ago)” without a second phone. */
    fun seedDemoStalePeer(minutesAgo: Int = 12) {
        val current = _crew.value ?: return
        val existing = current.members.firstOrNull { it.displayName == "Alex" }
        val peerId = existing?.id ?: UUID.randomUUID().toString().uppercase()
        if (existing == null) {
            _crew.value = current.copy(
                members = current.members + Member(
                    id = peerId,
                    displayName = "Alex",
                    isSelf = false,
                    role = Member.Role.member,
                    avatarHue = 0.08f,
                )
            )
        }
        _lastKnownByMember.update {
            it + (peerId to LocationSample(
                id = UUID.randomUUID().toString().uppercase(),
                memberId = peerId,
                latitude = 37.7699,
                longitude = -122.4850,
                accuracy = 25.0,
                recordedAtEpochMs = System.currentTimeMillis() - minutesAgo * 60_000L,
                source = LocationSample.Source.peer,
            ))
        }
    }

    companion object {
        fun makeSessionCode(): String {
            val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
            return (0 until 6).map { alphabet.random() }.joinToString("")
        }

        fun defaultMeetPoints(): List<MeetPoint> = listOf(
            MeetPoint(
                id = UUID.randomUUID().toString().uppercase(),
                name = "Ferris Wheel",
                latitude = 37.7694,
                longitude = -122.4862,
                note = "Main visual landmark",
            ),
            MeetPoint(
                id = UUID.randomUUID().toString().uppercase(),
                name = "Camp B",
                latitude = 37.7710,
                longitude = -122.4825,
                note = "Crew tents",
            ),
            MeetPoint(
                id = UUID.randomUUID().toString().uppercase(),
                name = "Med Tent",
                latitude = 37.7680,
                longitude = -122.4840,
                note = "If anyone is hurt",
            ),
        )
    }
}
