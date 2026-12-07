package com.andrewmetry.newsprompter.ui.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.andrewmetry.newsprompter.AppGraph
import com.andrewmetry.newsprompter.cloud.Notifications
import com.andrewmetry.newsprompter.ui.components.PrimaryButton
import com.andrewmetry.newsprompter.ui.components.QuietButton
import com.andrewmetry.newsprompter.ui.components.SecondaryButton
import com.andrewmetry.newsprompter.ui.components.rememberDriveSignIn
import com.andrewmetry.newsprompter.ui.theme.NP
import com.andrewmetry.newsprompter.util.OnResume
import com.andrewmetry.newsprompter.util.openNotificationSettings
import kotlinx.coroutines.launch

private data class IntroPage(val kicker: String, val title: String, val body: String, val art: Art)
private enum class Art { PROMPTER, BELL, UPLOAD }

private val pages = listOf(
    IntroPage(
        kicker = "READ WHILE YOU FILM",
        title = "Your script, right by the lens",
        body = "The script scrolls next to your camera preview so your eyes stay close to the lens. Arabic and English both read naturally.",
        art = Art.PROMPTER,
    ),
    IntroPage(
        kicker = "BREAKING NEWS",
        title = "Stories arrive as alerts",
        body = "When your assistant drops a story into your Drive, it pops up on screen. Tap it and the script opens in the prompter, ready to film.",
        art = Art.BELL,
    ),
    IntroPage(
        kicker = "CONNECT & ALLOW ALERTS",
        title = "Don't miss a story",
        body = "Sign in with Google so assignments arrive from your Drive and finished videos upload to it automatically. Allow notifications so new stories pop up right away.",
        art = Art.UPLOAD,
    ),
)

@Composable
fun OnboardingScreen(onFinished: () -> Unit) {
    val context = LocalContext.current
    val pager = rememberPagerState(pageCount = { pages.size })
    val scope = rememberCoroutineScope()
    var notificationsOn by remember { mutableStateOf(Notifications.canPost(context)) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        AppGraph.settings.notificationPermissionAsked = true
        notificationsOn = Notifications.canPost(context)
    }
    OnResume { notificationsOn = Notifications.canPost(context) }
    val driveEmail by AppGraph.settings.driveEmail.collectAsState()
    var signInMessage by remember { mutableStateOf<String?>(null) }
    val signIn = rememberDriveSignIn { _, msg -> signInMessage = msg }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color(0xFF16130C),
                    0.45f to NP.Background,
                    1f to NP.Background,
                )
            )
            .systemBarsPadding()
    ) {
        Column(Modifier.fillMaxSize()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("News Prompter", style = MaterialTheme.typography.titleLarge, color = NP.Gold, modifier = Modifier.weight(1f))
                if (pager.currentPage < pages.lastIndex) QuietButton("Skip intro", onClick = onFinished)
            }

            HorizontalPager(state = pager, modifier = Modifier.weight(1f)) { index ->
                val page = pages[index]
                Column(
                    Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) { IntroArt(page.art) }
                    Spacer(Modifier.height(32.dp))
                    Text(page.kicker, style = MaterialTheme.typography.labelSmall, color = NP.Gold)
                    Spacer(Modifier.height(10.dp))
                    Text(page.title, style = MaterialTheme.typography.displaySmall, color = NP.Text, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(14.dp))
                    Text(page.body, style = MaterialTheme.typography.bodyLarge, color = NP.Muted, textAlign = TextAlign.Center)
                }
            }

            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.Center,
            ) {
                repeat(pages.size) { i ->
                    val selected = i == pager.currentPage
                    val width by animateDpAsState(if (selected) 28.dp else 8.dp, label = "dot")
                    val color by animateColorAsState(if (selected) NP.Gold else NP.Outline, label = "dotColor")
                    Box(
                        Modifier
                            .padding(horizontal = 4.dp)
                            .height(8.dp)
                            .width(width)
                            .clip(RoundedCornerShape(50))
                            .background(color)
                    )
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 20.dp),
            ) {
                val last = pager.currentPage == pages.lastIndex
                if (!last) {
                    PrimaryButton(
                        "Next",
                        onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    if (driveEmail == null) {
                        SecondaryButton(
                            "Sign in with Google (Drive)",
                            onClick = signIn,
                            modifier = Modifier.fillMaxWidth(),
                            tint = NP.Gold,
                        )
                        Spacer(Modifier.height(10.dp))
                    } else {
                        Text(
                            "Google Drive connected: $driveEmail",
                            style = MaterialTheme.typography.bodyMedium,
                            color = NP.Green,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            textAlign = TextAlign.Center,
                        )
                    }
                    signInMessage?.takeIf { driveEmail == null }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall, color = NP.Gold, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
                    }
                    if (!notificationsOn) {
                        PrimaryButton(
                            "Allow notifications",
                            onClick = {
                                if (Build.VERSION.SDK_INT >= 33 && !AppGraph.settings.notificationPermissionAsked) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    context.openNotificationSettings()
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Spacer(Modifier.height(10.dp))
                        SecondaryButton("Not now — start using the app", onClick = onFinished, modifier = Modifier.fillMaxWidth())
                    } else {
                        Text(
                            "Notifications are on. You're all set.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = NP.Green,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 10.dp),
                            textAlign = TextAlign.Center,
                        )
                        PrimaryButton("Get started", onClick = onFinished, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}

@Composable
private fun IntroArt(art: Art) {
    Canvas(Modifier.fillMaxSize()) {
        // Soft glow behind every illustration.
        drawCircle(
            brush = Brush.radialGradient(listOf(NP.Gold.copy(alpha = 0.22f), Color.Transparent)),
            radius = size.minDimension / 2f,
        )
        when (art) {
            Art.PROMPTER -> drawPrompter()
            Art.BELL -> drawBell()
            Art.UPLOAD -> drawUpload()
        }
    }
}

private fun DrawScope.drawPrompter() {
    val w = size.width * 0.52f
    val h = size.height * 0.78f
    val left = (size.width - w) / 2f
    val top = (size.height - h) / 2f
    drawRoundRect(NP.SurfaceHigh, Offset(left, top), Size(w, h), CornerRadius(28f, 28f))
    drawRoundRect(NP.Outline, Offset(left, top), Size(w, h), CornerRadius(28f, 28f), style = Stroke(3f))
    // camera preview block
    drawRoundRect(Color(0xFF2A2F3D), Offset(left + 14f, top + 18f), Size(w - 28f, h * 0.36f), CornerRadius(16f, 16f))
    drawCircle(NP.Muted.copy(alpha = 0.6f), radius = h * 0.07f, center = Offset(left + w / 2f, top + 18f + h * 0.15f))
    drawRoundRect(NP.Muted.copy(alpha = 0.4f), Offset(left + w / 2f - h * 0.11f, top + 18f + h * 0.24f), Size(h * 0.22f, h * 0.1f), CornerRadius(30f, 30f))
    // script lines with guide band
    val linesTop = top + h * 0.46f
    drawRect(NP.Gold.copy(alpha = 0.16f), Offset(left + 6f, linesTop + 30f), Size(w - 12f, 26f))
    val widths = listOf(0.62f, 0.78f, 0.7f, 0.5f, 0.66f)
    widths.forEachIndexed { i, f ->
        val y = linesTop + 16f + i * 26f
        drawLine(
            color = if (i == 1) NP.Text else NP.Text.copy(alpha = 0.35f),
            start = Offset(left + w - 20f - (w - 40f) * f, y + 27f),
            end = Offset(left + w - 20f, y + 27f),
            strokeWidth = 9f,
            cap = StrokeCap.Round,
        )
    }
    drawCircle(NP.Red, radius = 14f, center = Offset(left + w - 26f, top + 34f))
}

private fun DrawScope.drawBell() {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val r = size.minDimension * 0.26f
    val bell = Path().apply {
        moveTo(cx - r, cy + r * 0.55f)
        cubicTo(cx - r * 0.85f, cy + r * 0.2f, cx - r * 0.85f, cy - r * 0.2f, cx - r * 0.8f, cy - r * 0.45f)
        cubicTo(cx - r * 0.7f, cy - r * 1.1f, cx + r * 0.7f, cy - r * 1.1f, cx + r * 0.8f, cy - r * 0.45f)
        cubicTo(cx + r * 0.85f, cy - r * 0.2f, cx + r * 0.85f, cy + r * 0.2f, cx + r, cy + r * 0.55f)
        close()
    }
    drawPath(bell, NP.Gold)
    drawRoundRect(NP.Gold, Offset(cx - r * 1.1f, cy + r * 0.5f), Size(r * 2.2f, r * 0.22f), CornerRadius(12f, 12f))
    drawCircle(NP.Gold, radius = r * 0.2f, center = Offset(cx, cy + r * 0.92f))
    drawCircle(NP.Red, radius = r * 0.32f, center = Offset(cx + r * 0.85f, cy - r * 0.85f))
    drawCircle(NP.Background, radius = r * 0.32f, center = Offset(cx + r * 0.85f, cy - r * 0.85f), style = Stroke(8f))
}

private fun DrawScope.drawUpload() {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val r = size.minDimension * 0.2f
    // cloud
    drawCircle(NP.SurfaceHigher, radius = r, center = Offset(cx, cy - r * 0.2f))
    drawCircle(NP.SurfaceHigher, radius = r * 0.75f, center = Offset(cx - r * 1.05f, cy + r * 0.2f))
    drawCircle(NP.SurfaceHigher, radius = r * 0.8f, center = Offset(cx + r * 1.05f, cy + r * 0.15f))
    drawRoundRect(NP.SurfaceHigher, Offset(cx - r * 1.8f, cy + r * 0.1f), Size(r * 3.6f, r * 0.9f), CornerRadius(r * 0.45f, r * 0.45f))
    // arrow
    drawLine(NP.Gold, Offset(cx, cy + r * 0.7f), Offset(cx, cy - r * 0.5f), strokeWidth = 14f, cap = StrokeCap.Round)
    drawLine(NP.Gold, Offset(cx, cy - r * 0.55f), Offset(cx - r * 0.45f, cy - r * 0.1f), strokeWidth = 14f, cap = StrokeCap.Round)
    drawLine(NP.Gold, Offset(cx, cy - r * 0.55f), Offset(cx + r * 0.45f, cy - r * 0.1f), strokeWidth = 14f, cap = StrokeCap.Round)
    drawCircle(NP.Green, radius = r * 0.28f, center = Offset(cx + r * 1.5f, cy + r * 0.95f))
}
