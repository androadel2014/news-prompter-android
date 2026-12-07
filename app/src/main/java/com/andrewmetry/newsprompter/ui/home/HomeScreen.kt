package com.andrewmetry.newsprompter.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andrewmetry.newsprompter.AppGraph
import com.andrewmetry.newsprompter.data.UploadState
import com.andrewmetry.newsprompter.ui.theme.NP

enum class HomeTab(val label: String, val glyph: String) {
    SCRIPTS("Scripts", "¶"),
    ASSIGNMENTS("Assignments", "✦"),
    RECORDINGS("Recordings", "●"),
}

@Composable
fun HomeScreen(
    selectedTab: HomeTab,
    onSelectTab: (HomeTab) -> Unit,
    onNewScript: () -> Unit,
    onEditScript: (String) -> Unit,
    onPromptScript: (String) -> Unit,
    onFilmAssignment: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val assignments by AppGraph.assignments.items.collectAsState()
    val recordings by AppGraph.recordings.items.collectAsState()
    val unread = assignments.count { !it.hidden && !it.opened }
    val pendingUploads = recordings.count { it.uploadState != UploadState.UPLOADED }
    val snackbar = remember { SnackbarHostState() }

    Scaffold(
        containerColor = NP.Background,
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (selectedTab == HomeTab.SCRIPTS) {
                ExtendedFloatingActionButton(
                    onClick = onNewScript,
                    containerColor = NP.Gold,
                    contentColor = NP.OnGold,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.heightIn(min = 56.dp),
                ) {
                    Text("+  New script", style = MaterialTheme.typography.labelLarge)
                }
            }
        },
        bottomBar = {
            NavigationBar(containerColor = NP.Surface, tonalElevation = 0.dp) {
                HomeTab.entries.forEach { tab ->
                    val count = when (tab) {
                        HomeTab.ASSIGNMENTS -> unread
                        HomeTab.RECORDINGS -> pendingUploads
                        else -> 0
                    }
                    NavigationBarItem(
                        selected = tab == selectedTab,
                        onClick = { onSelectTab(tab) },
                        icon = {
                            BadgedBox(badge = {
                                if (count > 0) Badge(containerColor = NP.Red) { Text("$count") }
                            }) {
                                Text(tab.glyph, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                            }
                        },
                        label = { Text(tab.label, style = MaterialTheme.typography.labelMedium) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = NP.OnGold,
                            selectedTextColor = NP.Gold,
                            indicatorColor = NP.Gold,
                            unselectedIconColor = NP.Muted,
                            unselectedTextColor = NP.Muted,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        Box(
            Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            when (selectedTab) {
                HomeTab.SCRIPTS -> ScriptsTab(
                    onNew = onNewScript,
                    onEdit = onEditScript,
                    onPrompt = onPromptScript,
                    onOpenSettings = onOpenSettings,
                )
                HomeTab.ASSIGNMENTS -> AssignmentsTab(
                    onFilm = onFilmAssignment,
                    snackbar = snackbar,
                )
                HomeTab.RECORDINGS -> RecordingsTab(
                    snackbar = snackbar,
                    onGoToScripts = { onSelectTab(HomeTab.SCRIPTS) },
                )
            }
        }
    }
}
