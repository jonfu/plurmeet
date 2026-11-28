package com.jonfu.plurmeet.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.jonfu.plurmeet.model.FestivalDutyCycle
import com.jonfu.plurmeet.service.CrewSessionStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FestivalModeScreen(store: CrewSessionStore) {
    val festivalOn by store.festivalModeActive.collectAsState()
    val network by store.networkStatus.collectAsState()
    val duty by store.dutyCycle.collectAsState()
    val crew by store.crew.collectAsState()
    val status by store.statusMessage.collectAsState()
    val seenPeers by store.ble.seenPeers.collectAsState()
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        while (isActive) {
            store.pollRadios()
            store.ingestLocalLocationIfNeeded()
            delay(10_000)
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Festival") })
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column {
                    Text(network.label, style = MaterialTheme.typography.titleLarge)
                    Text(
                        if (festivalOn) "Radios active" else "Radios idle",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = festivalOn,
                    onCheckedChange = { on ->
                        if (on) store.startFestivalMode() else store.stopFestivalMode()
                    },
                )
            }
            Text(
                "Nearby presence uses Bluetooth LE (cross-platform path). " +
                    "No Multipeer on Android. Last-known pins always show age when older than 1 minute.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("Duty cycle", style = MaterialTheme.typography.titleMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FestivalDutyCycle.all.forEach { cycle ->
                    FilterChip(
                        selected = duty == cycle,
                        onClick = { store.setDutyCycle(cycle) },
                        label = { Text(cycle.title) },
                    )
                }
            }
            Text(
                duty.subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Text("Actions", style = MaterialTheme.typography.titleMedium)
            Button(
                onClick = { scope.launch { store.publishSelfLocation() } },
                enabled = crew != null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Publish my last-known now") }
            OutlinedButton(
                onClick = { store.seedDemoStalePeer(12) },
                enabled = crew != null,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Seed demo stale peer (12 min)") }

            crew?.let { c ->
                Text("Meet-up", style = MaterialTheme.typography.titleMedium)
                c.meetPoints.forEach { point ->
                    OutlinedButton(
                        onClick = { store.goToMeetPoint(point) },
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            Text(point.name)
                            point.note?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            Text("Peers", style = MaterialTheme.typography.titleMedium)
            Text("BLE sightings: ${seenPeers.size}")

            status?.let {
                Spacer(Modifier.height(8.dp))
                Text(it, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
