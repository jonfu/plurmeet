package com.jonfu.plurmeet.ui.screens

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import com.jonfu.plurmeet.service.CrewSessionStore
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrewJoinScreen(store: CrewSessionStore) {
    val crew by store.crew.collectAsState()
    val displayName by store.displayName.collectAsState()
    val status by store.statusMessage.collectAsState()
    var crewName by remember { mutableStateOf("Weekend Crew") }
    var joinCode by remember { mutableStateOf("") }
    var showScannerStub by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Crew") })
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("You", style = MaterialTheme.typography.titleMedium)
            OutlinedTextField(
                value = displayName,
                onValueChange = { store.setDisplayName(it) },
                label = { Text("Display name") },
                modifier = Modifier.fillMaxWidth(),
            )

            val current = crew
            if (current != null) {
                Text("Current crew", style = MaterialTheme.typography.titleMedium)
                Text("Name: ${current.name}")
                Text("Code: ${current.sessionCode}")
                Text(
                    "Expires: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT)
                        .format(Date(current.expiresAtEpochMs))
                )
                QrCodeImage(
                    payload = "plurmeet://join/${current.sessionCode}",
                    modifier = Modifier
                        .size(200.dp)
                        .align(Alignment.CenterHorizontally),
                )
                TextButton(onClick = { store.leaveCrew() }) {
                    Text("Leave crew", color = MaterialTheme.colorScheme.error)
                }
            } else {
                Text("Create", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = crewName,
                    onValueChange = { crewName = it },
                    label = { Text("Crew name") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = { store.createCrew(crewName) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Create crew + session code") }

                Text("Join", style = MaterialTheme.typography.titleMedium)
                OutlinedTextField(
                    value = joinCode,
                    onValueChange = { joinCode = it.uppercase() },
                    label = { Text("Session code") },
                    modifier = Modifier.fillMaxWidth(),
                )
                Button(
                    onClick = {
                        val code = joinCode.trim()
                        if (code.isNotEmpty()) store.joinCrew(code)
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Join with code") }
                OutlinedButton(
                    onClick = { showScannerStub = true },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Scan QR (stub)") }
            }

            if (showScannerStub) {
                Text(
                    "Camera QR scanner is stubbed in this scaffold. Type the session code instead.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = { showScannerStub = false }) { Text("Close stub") }
            }

            status?.let {
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
private fun QrCodeImage(payload: String, modifier: Modifier = Modifier) {
    val bitmap = remember(payload) { encodeQr(payload, 512) }
    if (bitmap != null) {
        Image(bitmap = bitmap.asImageBitmap(), contentDescription = "Join QR", modifier = modifier)
    }
}

private fun encodeQr(payload: String, size: Int): Bitmap? = try {
    val bits = QRCodeWriter().encode(payload, BarcodeFormat.QR_CODE, size, size)
    val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.RGB_565)
    for (x in 0 until size) {
        for (y in 0 until size) {
            bmp.setPixel(x, y, if (bits[x, y]) AndroidColor.BLACK else AndroidColor.WHITE)
        }
    }
    bmp
} catch (_: Exception) {
    null
}
