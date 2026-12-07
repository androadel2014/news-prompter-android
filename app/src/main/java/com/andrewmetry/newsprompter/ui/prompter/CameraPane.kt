package com.andrewmetry.newsprompter.ui.prompter

import androidx.camera.view.PreviewView
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.andrewmetry.newsprompter.camera.RecorderController
import com.andrewmetry.newsprompter.ui.components.PrimaryButton
import com.andrewmetry.newsprompter.ui.components.QuietButton
import com.andrewmetry.newsprompter.ui.components.SecondaryButton
import com.andrewmetry.newsprompter.ui.theme.NP
import com.andrewmetry.newsprompter.util.Format

private val PreviewShape = RoundedCornerShape(16.dp)

/** Portrait phone-camera proportions (the camera's 16:9 stream, held upright). */
private const val PORTRAIT_RATIO = 9f / 16f

/**
 * A compact strip: on the left a small portrait 9:16 preview (never stretched), on the right
 * the camera status, REC timer and camera switch. The script keeps the rest of the screen.
 */
@Composable
fun CameraStrip(
    controller: RecorderController,
    front: Boolean,
    cameraGranted: Boolean,
    micGranted: Boolean,
    askedBefore: Boolean,
    onAllowCamera: () -> Unit,
    onAllowMic: () -> Unit,
    onOpenSettings: () -> Unit,
    onSwitchCamera: () -> Unit,
    onTurnCameraOff: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .background(NP.Background)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .aspectRatio(PORTRAIT_RATIO)
        ) {
            if (cameraGranted) {
                CameraPreviewBox(controller, front, Modifier.fillMaxSize())
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .clip(PreviewShape)
                        .background(NP.Surface)
                        .border(1.dp, NP.Outline, PreviewShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Camera\noff", color = NP.Faint, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                }
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(
            Modifier
                .weight(1f)
                .fillMaxHeight()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically),
        ) {
            if (!cameraGranted) {
                Text("Camera access needed", style = MaterialTheme.typography.titleSmall, color = NP.Text)
                Text(
                    "To film yourself while you read, allow the camera and microphone.",
                    style = MaterialTheme.typography.bodySmall,
                    color = NP.Muted,
                )
                PrimaryButton("Allow camera & microphone", onClick = onAllowCamera, minHeight = 44.dp, modifier = Modifier.fillMaxWidth())
                if (askedBefore) SecondaryButton("Open phone settings", onClick = onOpenSettings, minHeight = 42.dp, modifier = Modifier.fillMaxWidth())
                QuietButton("Turn camera off", onClick = onTurnCameraOff)
            } else {
                if (controller.isRecording) {
                    RecBadge(controller.elapsedMs)
                } else {
                    Text(
                        if (front) "FRONT CAMERA" else "BACK CAMERA",
                        style = MaterialTheme.typography.labelSmall,
                        color = NP.Muted,
                    )
                }
                controller.cameraError?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = NP.Gold)
                }
                if (!controller.isRecording) {
                    SecondaryButton(
                        if (front) "Switch to back camera" else "Switch to front camera",
                        onClick = onSwitchCamera,
                        minHeight = 44.dp,
                        horizontalPadding = 10.dp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (!micGranted) {
                    Text("Microphone is off — the video will have no sound.", style = MaterialTheme.typography.bodySmall, color = NP.Gold)
                    QuietButton("Allow microphone", onClick = onAllowMic, tint = NP.Gold)
                }
            }
        }
    }
}

@Composable
private fun CameraPreviewBox(controller: RecorderController, front: Boolean, modifier: Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            // FILL_CENTER keeps proportions; with a matching 9:16 box nothing is cropped either.
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    LaunchedEffect(front) { controller.bind(owner, previewView, front) }
    DisposableEffect(Unit) { onDispose { controller.unbind() } }

    val recording = controller.isRecording
    Box(
        modifier
            .clip(PreviewShape)
            .background(Color(0xFF101217))
            .border(if (recording) 3.dp else 1.dp, if (recording) NP.Red else NP.Outline, PreviewShape)
    ) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        if (!controller.cameraReady && controller.cameraError == null) {
            Text("Starting…", color = NP.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.align(Alignment.Center))
        }
        if (recording) {
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(NP.Red)
            )
        }
    }
}

@Composable
fun RecBadge(elapsedMs: Long, modifier: Modifier = Modifier) {
    val pulse = rememberInfiniteTransition(label = "rec")
    val dotAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse),
        label = "recDot",
    )
    Row(
        modifier
            .clip(RoundedCornerShape(50))
            .background(NP.Red)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(9.dp)
                .graphicsLayer { alpha = dotAlpha }
                .clip(CircleShape)
                .background(Color.White)
        )
        Spacer(Modifier.width(8.dp))
        Text("REC  ${Format.duration(elapsedMs)}", color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}
