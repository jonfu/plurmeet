package com.jonfu.plurmeet.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.LatLng
import com.google.maps.android.compose.GoogleMap
import com.google.maps.android.compose.Marker
import com.google.maps.android.compose.MarkerState
import com.google.maps.android.compose.rememberCameraPositionState
import com.jonfu.plurmeet.service.CrewSessionStore
import com.jonfu.plurmeet.util.StaleAgeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CrewMapScreen(store: CrewSessionStore) {
    val crew by store.crew.collectAsState()
    val lastKnown by store.lastKnownByMember.collectAsState()
    val selfId by store.selfMemberId.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val defaultCenter = LatLng(37.7694, -122.4862)
    val cameraPositionState = rememberCameraPositionState {
        position = CameraPosition.fromLatLngZoom(defaultCenter, 15f)
    }

    LaunchedEffect(Unit) {
        store.pollRadios()
        store.ingestLocalLocationIfNeeded()
        while (isActive) {
            now = System.currentTimeMillis()
            store.pollRadios()
            store.ingestLocalLocationIfNeeded()
            delay(15_000)
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text("Map") },
            actions = {
                TextButton(onClick = {
                    val sample = lastKnown[selfId]
                    if (sample != null) {
                        cameraPositionState.move(
                            CameraUpdateFactory.newLatLngZoom(
                                LatLng(sample.latitude, sample.longitude),
                                15f,
                            )
                        )
                    }
                }) { Text("Recenter") }
            },
        )

        Box(Modifier.weight(1f).fillMaxWidth()) {
            GoogleMap(
                modifier = Modifier.fillMaxSize(),
                cameraPositionState = cameraPositionState,
            ) {
                val current = crew
                if (current != null) {
                    current.meetPoints.forEach { point ->
                        Marker(
                            state = MarkerState(LatLng(point.latitude, point.longitude)),
                            title = point.name,
                            snippet = point.note,
                        )
                    }
                    current.members.forEach { member ->
                        val sample = lastKnown[member.id] ?: return@forEach
                        val name = if (member.isSelf) "You" else member.displayName
                        val title = StaleAgeFormatter.annotatedName(
                            name,
                            sample.recordedAtEpochMs,
                            now,
                        )
                        Marker(
                            state = MarkerState(LatLng(sample.latitude, sample.longitude)),
                            title = title,
                            snippet = sample.staleAgeLabel(now),
                        )
                    }
                }
            }

            // Overlay pin legend with explicit stale labels (mirrors iOS MemberMapPin copy).
            val current = crew
            if (current != null) {
                Column(
                    Modifier
                        .align(Alignment.TopStart)
                        .padding(12.dp)
                        .background(
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
                            RoundedCornerShape(10.dp),
                        )
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    current.members.forEach { member ->
                        val sample = lastKnown[member.id] ?: return@forEach
                        val name = if (member.isSelf) "You" else member.displayName
                        MemberPinLabel(
                            name = name,
                            hue = member.avatarHue,
                            recordedAtEpochMs = sample.recordedAtEpochMs,
                            isSelf = member.isSelf,
                            nowMs = now,
                        )
                    }
                }
            }
        }

        Column(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.95f))
                .padding(12.dp),
        ) {
            Text(
                "Pins show last-known with age. Older than 1 minute → “(x minutes ago)”. Never hidden.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val points = crew?.meetPoints.orEmpty()
            if (points.isNotEmpty()) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(top = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    points.forEach { point ->
                        OutlinedButton(onClick = { store.goToMeetPoint(point) }) {
                            Text(point.name)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MemberPinLabel(
    name: String,
    hue: Float,
    recordedAtEpochMs: Long,
    isSelf: Boolean,
    nowMs: Long,
) {
    val live = StaleAgeFormatter.isLive(recordedAtEpochMs, nowMs)
    val label = if (live) {
        "$name (Live)"
    } else {
        // Required copy: “(x minute ago)” / “(x minutes ago)”
        "$name ${StaleAgeFormatter.label(recordedAtEpochMs, nowMs)}"
    }
    val color = Color.hsv(
        (hue * 360f).roundToInt().toFloat(),
        0.65f,
        if (live) 0.75f else 0.45f,
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .clip(CircleShape)
                .background(color)
                .then(
                    if (!live) Modifier.border(2.dp, MaterialTheme.colorScheme.secondary, CircleShape)
                    else Modifier
                )
                .padding(8.dp),
        ) {
            Text(if (isSelf) "•" else "◆", color = Color.White, style = MaterialTheme.typography.labelSmall)
        }
        Text(label, style = MaterialTheme.typography.labelLarge)
    }
}
