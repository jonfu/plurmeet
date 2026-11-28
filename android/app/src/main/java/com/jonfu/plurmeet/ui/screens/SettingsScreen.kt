package com.jonfu.plurmeet.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.jonfu.plurmeet.R
import com.jonfu.plurmeet.service.CrewSessionStore

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(store: CrewSessionStore) {
    val crew by store.crew.collectAsState()

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Settings") })
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text("Honesty", style = MaterialTheme.typography.titleMedium)
            Text(
                stringResource(R.string.honesty_blurb),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("Permissions declared", style = MaterialTheme.typography.titleMedium)
            Text("Location: When In Use (Fused)")
            Text("Bluetooth: Central + Peripheral (advertise/scan + GATT)")
            Text("Internet: Opportunistic encrypted sync")
            Text("Camera: QR scan (stub)")

            Text("Cloud sync", style = MaterialTheme.typography.titleMedium)
            Text(
                "Server URL: ${store.syncClient.baseUrl ?: "TODO — not configured"}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                "Encrypted envelopes only. Server stores opaque blobs.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("Privacy", style = MaterialTheme.typography.titleMedium)
            TextButton(
                onClick = { store.clearLocationHistory() },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Clear local location history", color = MaterialTheme.colorScheme.error)
            }
            if (crew != null) {
                TextButton(
                    onClick = { store.leaveCrew() },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        "Leave crew & wipe Keystore keys",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}
