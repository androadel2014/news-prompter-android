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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.platform.LocalConfiguration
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

private val PaneShape = RoundedCornerShape(20.dp)

@Composable
fun CameraPane(
    controller: RecorderController,
    front: Boolean,
    micGranted: Boolean,
    onAllowMic: () -> Unit,
    onSwitchCamera: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val orientation = LocalConfiguration.current.orientation
    val previewView = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }

    // (Re)bind when the lens or the screen orientation changes (never mid-recording).
    LaunchedEffect(front, orientation) {
        controller.bind(owner, previewView, front)
    }
    DisposableEffect(Unit) {
        onDispose { controller.unbind() }
    }

    val recording = controller.isRecording
    Box(
        modifier
            .clip(PaneShape)
            .background(Color(0xFF101217))
            .border(if (recording) 3.dp else 1.dp, if (recording) NP.Red else NP.Outline, PaneShape)
    ) {
        AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())

        val error = controller.cameraError
        if (error != null) {
            Text(
                error,
                color = NP.Gold,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(20.dp),
            )
        } else if (!controller.cameraReady) {
            Text(
                "Starting camera…",
                color = NP.Muted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.align(Alignment.Center),
            )
        }

        Row(
            Modifier
                .align(Alignment.TopStart)
                .fillMaxWidth()
                .padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (recording) RecBadge(controller.elapsedMs) else CameraLabel(if (front) "FRONT CAMERA" else "BACK CAMERA")
            Spacer(Modifier.weight(1f))
            if (!recording) {
                SecondaryButton(
                    if (front) "Switch to back" else "Switch to front",
                    onClick = onSwitchCamera,
                    minHeight = 40.dp,
                    horizontalPadding = 10.dp,
                )
            }
        }

        if (!micGranted) {
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "Microphone is off — video will have no sound",
                    color = NP.Gold,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.weight(1f),
                )
                QuietButton("Allow microphone", onClick = onAllowMic, tint = NP.Gold)
            }
        }
    }
}

@Composable
private fun CameraLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = Color.White,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.Black.copy(alpha = 0.55f))
            .padding(horizontal = 10.dp, vertical = 6.dp),
    )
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

/** Shown in place of the preview until camera permission is granted. */
@Composable
fun CameraPermissionCard(
    askedBefore: Boolean,
    onAllow: () -> Unit,
    onOpenSettings: () -> Unit,
    onTurnCameraOff: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .clip(PaneShape)
            .background(NP.Surface)
            .border(1.dp, NP.Outline, PaneShape),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("Camera access needed", style = MaterialTheme.typography.titleMedium, color = NP.Text)
            Spacer(Modifier.height(6.dp))
            Text(
                "To film yourself while you read, News Prompter needs the camera and microphone. Your videos stay on this phone until they upload to your assistant.",
                style = MaterialTheme.typography.bodyMedium,
                color = NP.Muted,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(12.dp))
            PrimaryButton("Allow camera & microphone", onClick = onAllow, modifier = Modifier.fillMaxWidth(), minHeight = 48.dp)
            if (askedBefore) {
                Spacer(Modifier.height(6.dp))
                SecondaryButton("Open phone settings", onClick = onOpenSettings, modifier = Modifier.fillMaxWidth(), minHeight = 46.dp)
            }
            QuietButton("Turn camera off — just read", onClick = onTurnCameraOff)
        }
    }
}
