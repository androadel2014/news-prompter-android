package com.andrewmetry.newsprompter.ui.settings

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.andrewmetry.newsprompter.cloud.CloudStatus
import com.andrewmetry.newsprompter.cloud.CloudSync
import com.andrewmetry.newsprompter.cloud.Notifications
import com.andrewmetry.newsprompter.data.PrompterLimits
import com.andrewmetry.newsprompter.ui.components.AppCard
import com.andrewmetry.newsprompter.ui.components.QuietButton
import com.andrewmetry.newsprompter.ui.components.SecondaryButton
import com.andrewmetry.newsprompter.ui.components.StatusPill
import com.andrewmetry.newsprompter.ui.theme.NP
import com.andrewmetry.newsprompter.util.OnResume
import com.andrewmetry.newsprompter.util.openNotificationSettings
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(onBack: () -> Unit, onReplayIntro: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cloud by CloudSync.status.collectAsState()
    var token by remember { mutableStateOf<String?>(null) }
    var copied by remember { mutableStateOf(false) }
    var notificationsOn by remember { mutableStateOf(Notifications.canPost(context)) }
    OnResume { notificationsOn = Notifications.canPost(context) }
    LaunchedEffect(cloud) { if (cloud is CloudStatus.Ready) token = CloudSync.deviceToken() }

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
                Text("Cloud connection", style = MaterialTheme.typography.titleMedium, color = NP.Text)
                Spacer(Modifier.height(8.dp))
                val (label, color, detail) = when (val s = cloud) {
                    CloudStatus.NotConfigured -> Triple(
                        "Not connected", NP.Blue,
                        "This build has the placeholder Firebase file. Add your real google-services.json (README → Firebase setup) and rebuild.",
                    )
                    CloudStatus.Connecting -> Triple("Connecting…", NP.Gold, "Signing in to Firebase.")
                    CloudStatus.Ready -> Triple(
                        "Connected", NP.Green,
                        "Listening for assignments on topic “${CloudConfig.TOPIC}”. Videos upload to Firebase Storage under recordings/.",
                    )
                    is CloudStatus.Problem -> Triple("Problem", NP.Red, s.message)
                }
                StatusPill(label, color)
                Spacer(Modifier.height(8.dp))
                Text(detail, style = MaterialTheme.typography.bodyMedium, color = NP.Muted)
                if (cloud !is CloudStatus.NotConfigured) {
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton("Reconnect now", onClick = { scope.launch { CloudSync.connect() } }, minHeight = 46.dp)
                }
            }

            AppCard {
                Text("Notifications", style = MaterialTheme.typography.titleMedium, color = NP.Text)
                Spacer(Modifier.height(8.dp))
                StatusPill(if (notificationsOn) "On" else "Off", if (notificationsOn) NP.Green else NP.Gold)
                Spacer(Modifier.height(8.dp))
                Text(
                    if (notificationsOn) "New assignments pop up on screen as soon as they're sent."
                    else "New assignments won't pop up. Turn notifications on in the phone's settings.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NP.Muted,
                )
                Spacer(Modifier.height(10.dp))
                SecondaryButton("Open notification settings", onClick = { context.openNotificationSettings() }, minHeight = 46.dp)
            }

            if (token != null) {
                AppCard {
                    Text("This phone's push token", style = MaterialTheme.typography.titleMedium, color = NP.Text)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Only needed if your assistant wants to send to this one phone with --token instead of the shared topic.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = NP.Muted,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        token!!.take(48) + "…",
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        color = NP.Faint,
                    )
                    Spacer(Modifier.height(10.dp))
                    SecondaryButton(
                        if (copied) "Copied" else "Copy token",
                        onClick = {
                            copyToClipboard(context, "FCM token", token!!)
                            copied = true
                        },
                        minHeight = 46.dp,
                    )
                }
            }

            AppCard {
                Text("Prompter defaults", style = MaterialTheme.typography.titleMedium, color = NP.Text)
                Spacer(Modifier.height(6.dp))
                Text(
                    "Speed ${PrompterLimits.SPEED_MIN}–${PrompterLimits.SPEED_MAX} (default ${PrompterLimits.SPEED_DEFAULT}), text size ${PrompterLimits.FONT_MIN}–${PrompterLimits.FONT_MAX} (default ${PrompterLimits.FONT_DEFAULT}). Your current choices are remembered automatically.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = NP.Muted,
                )
                Spacer(Modifier.height(10.dp))
                SecondaryButton(
                    "Reset prompter settings",
                    onClick = { AppGraph.settings.update { com.andrewmetry.newsprompter.data.PrompterSettings() } },
                    minHeight = 46.dp,
                )
            }

            AppCard {
                Text("About", style = MaterialTheme.typography.titleMedium, color = NP.Text)
                Spacer(Modifier.height(6.dp))
                Text(
                    "News Prompter ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})\nVideos are stored in this app's private folder:\n${RecorderController.recordingsDir(context).absolutePath}",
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
