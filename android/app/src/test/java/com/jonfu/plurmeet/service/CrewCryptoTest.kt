package com.jonfu.plurmeet.service

import com.jonfu.plurmeet.model.AppleDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.util.UUID

class CrewCryptoTest {
    @Test
    fun sealAndOpenRoundTrip() {
        val crewId = UUID.randomUUID().toString().uppercase()
        val material = CrewKeyMaterial.generate(crewId)
        val memberId = UUID.randomUUID().toString().uppercase()
        val recordedMs = System.currentTimeMillis() - 5 * 60_000L
        val payload = CrewCrypto.LocationPayload(
            memberId = memberId,
            latitude = 37.7694,
            longitude = -122.4862,
            accuracy = 12.0,
            recordedAt = AppleDate.epochMsToReferenceSeconds(recordedMs),
            displayName = "Alex",
        )
        val envelope = CrewCrypto.sealLocation(payload, material)
        assertEquals(crewId, envelope.crewId)
        val opened = CrewCrypto.openLocation(envelope, material)
        assertEquals(payload, opened)
    }

    @Test
    fun bleServiceUuidIsDeterministicAndRfc4122ish() {
        val material = CrewKeyMaterial.generate("AAAAAAAA-BBBB-CCCC-DDDD-EEEEEEEEEEEE")
        val a = material.bleServiceUuid()
        val b = material.bleServiceUuid()
        assertEquals(a, b)
        // Version nibble 4
        assertEquals(4, (a.version()))
        assertNotEquals(
            UUID.fromString("00000000-0000-0000-0000-000000000000"),
            a,
        )
    }
}
