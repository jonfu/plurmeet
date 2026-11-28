package com.jonfu.plurmeet.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import com.jonfu.plurmeet.model.LocationSample
import com.jonfu.plurmeet.model.Member
import com.jonfu.plurmeet.model.MemberPresenceStatus
import com.jonfu.plurmeet.service.CrewSessionStore
import com.jonfu.plurmeet.util.StaleAgeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemberListScreen(store: CrewSessionStore) {
    val crew by store.crew.collectAsState()
    val lastKnown by store.lastKnownByMember.collectAsState()
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(Unit) {
        while (isActive) {
            now = System.currentTimeMillis()
            store.pollRadios()
            delay(15_000)
        }
    }

    Column(Modifier.fillMaxSize()) {
        TopAppBar(title = { Text("Members") })
        val current = crew
        if (current == null) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("No crew yet", style = MaterialTheme.typography.titleLarge)
                    Text(
                        "Create or join a crew to see members.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize().padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(current.members, key = { it.id }) { member ->
                    MemberRow(
                        member = member,
                        presence = store.presenceStatus(member),
                        sample = lastKnown[member.id],
                        nowMs = now,
                    )
                }
                item {
                    Text(
                        "Location age is always shown when a fix is not live (older than 1 minute). Staleness is never hidden.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun MemberRow(
    member: Member,
    presence: MemberPresenceStatus,
    sample: LocationSample?,
    nowMs: Long,
) {
    val hue = (member.avatarHue * 360f).roundToInt()
    val avatarColor = Color.hsv(hue.toFloat(), 0.55f, 0.85f)
    val presenceTitle = when (presence) {
        is MemberPresenceStatus.LastSeen ->
            StaleAgeFormatter.memberListAgeLine(presence.recordedAtEpochMs, nowMs)
        else -> presence.title(nowMs)
    }

    Row(
        Modifier.fillMaxWidth().padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(avatarColor),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                member.displayName.take(1),
                color = Color.White,
                style = MaterialTheme.typography.labelLarge,
            )
        }
        Column(Modifier.weight(1f)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(member.displayName, style = MaterialTheme.typography.titleMedium)
                if (member.isSelf) {
                    Text(
                        "You",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                presenceTitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (sample != null) {
                val ageLine = StaleAgeFormatter.memberListAgeLine(sample.recordedAtEpochMs, nowMs)
                Text(
                    ageLine,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (sample.isLive(nowMs)) {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    } else {
                        MaterialTheme.colorScheme.secondary
                    },
                )
            } else if (!member.isSelf) {
                Text(
                    "Location unknown",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
