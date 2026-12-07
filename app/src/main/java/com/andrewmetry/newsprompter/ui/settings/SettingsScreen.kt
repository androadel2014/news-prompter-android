package com.andrewmetry.newsprompter.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.andrewmetry.newsprompter.AppGraph
import com.andrewmetry.newsprompter.BuildConfig
import com.andrewmetry.newsprompter.camera.RecorderController
import com.andrewmetry.newsprompter.cloud.CloudConfig
import com.andrewmetry.newsprompter.cloud.Notifications
import com.andrewmetry.newsprompter.cloud.Push
import com.andrewmetry.newsprompter.cloud.TokenSyncWorker
import com.andrewmetry.newsprompter.data.PrompterLimits
import com.andrewmetry.newsprompter.data.PrompterSettings
import com.andrewmetry.newsprompter.drive.DriveConfig
import com.andrewmetry.newsprompter.drive.DriveStatus
import com.andrewmetry.newsprompter.drive.DriveSync
import com.andrewmetry.newsprompter.ui.components.AppCard
import com.andrewmetry.newsprompter.ui.components.PrimaryButton
import com.andrewmetry.newsprompter.ui.components.QuietButton
import com.andrewmetry.newsprompter.ui.components.SecondaryButton
import com.andrewmetry.newsprompter.ui.components.StatusPill
import com.andrewmetry.newsprompter.ui.components.rememberDriveSignIn
import com.andrewmetry.newsprompter.ui.theme.NP
import com.andrewmetry.newsprompter.util.OnResume
import com.andrewmetry.newsprompter.util.openNotificationSettings
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onBack: () -> Unit, onReplayIntro: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val drive by DriveSync.status.collectAsState()
    val driveEmail by AppGraph.settings.driveEmail.collectAsState()
    var message by remember { mutableStateOf<String?>(null) }
    var token by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    var notificationsOn by remember { mutableStateOf(Notifications.canPost(context)) }
    val pushConfigured = remember { CloudConfig.isConfigured(context) }
    OnResume { notificationsOn = Notifications.canPost(context) }
    LaunchedEffect(Unit) { token = Push.deviceToken(context) }
    val signIn = rememberDriveSignIn { _, msg -> message = msg }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(Modifier.padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            QuietButton("‹ Back", onClick = onBack, tint = NP.Text)
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Settings", style = MaterialTheme.typography.headlineMedium, color = NP.Text, modifier = Modifier.padding(start = 4.dp))

            AppCard {
                Text("Google Drive", style = MaterialTheme.typography.titleMedium, color = NP.Text)
                Spacer(Modifier.height(8.dp))
                val (label, color, detail) = when (val s = drive) {
                    DriveStatus.NotSignedIn -> Triple(
                        "Not signed in", NP.Blue,
                        "Sign in with ${DriveConfig.EXPECTED_ACCOUNT} to receive assignments and upload recordings. The prompter and camera work without it.",
                    )
                    DriveStatus.Connecting -> Triple("Connecting…", NP.Gold, "Checking Google Drive access.")
                    is DriveStatus.Ready -> Triple(
                        "Connected", NP.Green,
                        "Signed in as ${s.email}. Assignments come from News Prompter › Assignments; videos go to News Prompter › Recordings.",
                    )
                    DriveStatus.NeedsApproval -> Triple(
                        "Needs your OK", NP.Gold,
                        "Google wants you to confirm Drive access again. Tap Sign in with Google.",
                    )
                    is DriveStatus.Problem -> Triple("Problem", NP.Red, s.message)
                }
                StatusPill(label, color)
                Spacer(Modifier.height(8.dp))
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = NP.Muted)
                val email = driveEmail
                if (email != null && !email.equals(DriveConfig.EXPECTED_ACCOUNT, ignoreCase = true) && email.contains("@")) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "This isn't ${DriveConfig.EXPECTED_ACCOUNT}. It works only if the News Prompter folders are shared with $email.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NP.Gold,
                    )
                }
                message?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = MaterialTheme.typography.bodySmall, color = NP.Text)
                }
                Spacer(Modifier.height(10.dp))
                if (drive !is DriveStatus.Ready) {
                    PrimaryButton("Sign in with Google", onClick = signIn, minHeight = 48.dp)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SecondaryButton(
                            "Check Drive now",
                            onClick = {
                                scope.launch {
                                    message = DriveSync.refreshAssignments().fold(
                                        onSuccess = { "Drive is working. ${if (it == 0) "No new assignments." else "$it new assignment(s)."}" },
                                        onFailure = { DriveSync.friendlyMessage(it) },
                                    )
                                }
                            },
                            minHeight = 46.dp,
                        )
                        SecondaryButton("Use another account", onClick = signIn, minHeight = 46.dp)
                    }
                    QuietButton("Sign out of Drive on this phone", onClick = { DriveSync.signOut(); message = "Signed out. Videos keep waiting on this phone." })
                }
            }

            AppCard {
                Text("Assignment alerts", style = MaterialTheme.typography.titleMedium, color = NP.Text)
                Spacer(Modifier.height(8.dp))
                StatusPill(if (notificationsOn) "Notifications on" else "Notifications off", if (notificationsOn) NP.Green else NP.Gold)
                Spacer(Modifier.height(8.dp))
                Text(
                    when {
                        !pushConfigured -> "This build has the placeholder Firebase file, so pushes can't arrive yet (README → Firebase). You can still tap Check for new in Assignments."
                        driveEmail == null -> "Sign in to Google Drive so the app can hand its push address (fcm-token.txt) to your assistant."
                        AppGraph.settings.lastTokenWritten == token && token != null -> "Your assistant can reach this phone: its push address is saved in News Prompter › fcm-token.txt."
                        else -> "Saving this phone's push address to News Prompter › fcm-token.txt…"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = NP.Muted,
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SecondaryButton("Notification settings", onClick = { context.openNotificationSettings() }, minHeight = 46.dp)
                    if (pushConfigured && driveEmail != null) {
                        SecondaryButton("Re-send to Drive", onClick = { TokenSyncWorker.enqueue(context); message = "Push address will be re-saved to Drive." }, minHeight = 46.dp)
                    }
                }
                val t = token
                if (t != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(t.take(40) + "…", style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace), color = NP.Faint)
                    QuietButton(if (copied) "Copied" else "Copy push token", onClick = {
                        copyToClipboard(context, "FCM token", t)
                        copied = true
                    })
                }
            }

            AppCard {
                Text("Prompter defaults", style = MaterialTheme.typography.titleMedium, color = NP.Text)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Speed ${PrompterLimits.SPEED_MIN}–${PrompterLimits.SPEED_MAX} (default ${PrompterLimits.SPEED_DEFAULT}), font ${PrompterLimits.FONT_MIN}–${PrompterLimits.FONT_MAX} (default ${PrompterLimits.FONT_DEFAULT}), screen awake off by default. Your choices are remembered automatically.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NP.Muted,
                )
                Spacer(Modifier.height(10.dp))
                SecondaryButton(
                    "Reset prompter settings",
                    onClick = { AppGraph.settings.update { PrompterSettings() } },
                    minHeight = 46.dp,
                )
            }

            AppCard {
                Text("About", style = MaterialTheme.typography.titleMedium, color = NP.Text)
                Spacer(Modifier.height(6.dp))
                Text(
                    "News Prompter ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\nVideos are kept in this app's private folder until uploaded:\n${RecorderController.recordingsDir(context).absolutePath}",
                    style = MaterialTheme.typography.bodySmall,
                    color = NP.Faint,
                )
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Show the intro again", onClick = onReplayIntro, minHeight = 46.dp)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun copyToClipboard(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}
