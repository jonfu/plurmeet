package com.jonfu.plurmeet.service

import com.jonfu.plurmeet.model.SyncEnvelope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.format.DateTimeFormatter

/**
 * Thin HTTPS client for opportunistic encrypted blob sync.
 * TODO: set [baseUrl] to the production Worker once the thin sync server exists.
 */
class SyncClient(
    /** TODO: Replace with the real sync server URL (e.g. Cloudflare Worker). */
    var baseUrl: String? = null,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Serializable
    data class UploadBody(val crewId: String, val envelope: SyncEnvelope)

    sealed class SyncError(message: String) : Exception(message) {
        data object ServerUrlNotConfigured :
            SyncError("Sync server URL not configured (TODO)")

        class HttpStatus(code: Int) : SyncError("Sync HTTP $code")
        data object Decoding : SyncError("Failed to decode sync response")
    }

    suspend fun upload(envelope: SyncEnvelope) = withContext(Dispatchers.IO) {
        val base = baseUrl ?: throw SyncError.ServerUrlNotConfigured
        val url = URL(base.trimEnd('/') + "/v1/envelopes")
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            setRequestProperty("Content-Type", "application/json")
            doOutput = true
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        conn.outputStream.use { out ->
            out.write(json.encodeToString(UploadBody(envelope.crewId, envelope)).toByteArray())
        }
        val code = conn.responseCode
        conn.disconnect()
        if (code !in 200..299) throw SyncError.HttpStatus(code)
    }

    suspend fun fetchSince(crewId: String, sinceEpochMs: Long): List<SyncEnvelope> =
        withContext(Dispatchers.IO) {
            val base = baseUrl ?: throw SyncError.ServerUrlNotConfigured
            val sinceIso = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochMilli(sinceEpochMs))
            val url = URL(
                base.trimEnd('/') +
                    "/v1/envelopes?crewId=${crewId}&since=${java.net.URLEncoder.encode(sinceIso, "UTF-8")}"
            )
            val conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 10_000
                readTimeout = 10_000
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                throw SyncError.HttpStatus(code)
            }
            val body = conn.inputStream.bufferedReader().readText()
            conn.disconnect()
            try {
                json.decodeFromString<List<SyncEnvelope>>(body)
            } catch (_: Exception) {
                throw SyncError.Decoding
            }
        }
}
