package com.jonfu.plurmeet.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.QrCode
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.jonfu.plurmeet.service.CrewSessionStore
import com.jonfu.plurmeet.ui.screens.CrewJoinScreen
import com.jonfu.plurmeet.ui.screens.CrewMapScreen
import com.jonfu.plurmeet.ui.screens.FestivalModeScreen
import com.jonfu.plurmeet.ui.screens.MemberListScreen
import com.jonfu.plurmeet.ui.screens.SettingsScreen

@Composable
fun RootTabScreen(store: CrewSessionStore) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val tabs = listOf("Festival", "Map", "Crew", "Join", "Settings")
    val icons = listOf(
        Icons.Filled.WifiTethering,
        Icons.Filled.Map,
        Icons.Filled.Groups,
        Icons.Filled.QrCode,
        Icons.Filled.Settings,
    )

    Scaffold(
        bottomBar = {
            NavigationBar {
                tabs.forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = selected == index,
                        onClick = { selected = index },
                        icon = { Icon(icons[index], contentDescription = label) },
                        label = { Text(label) },
                    )
                }
            }
        }
    ) { padding ->
        androidx.compose.foundation.layout.Box(Modifier.padding(padding)) {
            when (selected) {
                0 -> FestivalModeScreen(store)
                1 -> CrewMapScreen(store)
                2 -> MemberListScreen(store)
                3 -> CrewJoinScreen(store)
                else -> SettingsScreen(store)
            }
        }
    }
}
