package com.andrewmetry.newsprompter.ui.prompter

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andrewmetry.newsprompter.data.PrompterLimits
import com.andrewmetry.newsprompter.data.PrompterSettings
import com.andrewmetry.newsprompter.ui.components.PrimaryButton
import com.andrewmetry.newsprompter.ui.components.QuietButton
import com.andrewmetry.newsprompter.ui.components.SecondaryButton
import com.andrewmetry.newsprompter.ui.components.SegmentedToggle
import com.andrewmetry.newsprompter.ui.theme.NP
import com.andrewmetry.newsprompter.util.Format
import kotlin.math.roundToInt

/** Every control on the prompter screen, as plain callbacks. */
class PrompterActions(
    val togglePlay: () -> Unit,
    val restart: () -> Unit,
    val previous: () -> Unit,
    val next: () -> Unit,
    /** Adds exactly [Int] to the speed (the steppers always pass −1 or +1). */
    val stepSpeed: (Int) -> Unit,
    val setSpeed: (Int) -> Unit,
    val stepFont: (Int) -> Unit,
    val setFont: (Int) -> Unit,
    val toggleMirror: () -> Unit,
    val toggleFullscreen: () -> Unit,
    val toggleCamera: () -> Unit,
    val switchCamera: () -> Unit,
    val setScriptOnTop: (Boolean) -> Unit,
    val setCameraAbove: (Boolean) -> Unit,
    val hideControls: () -> Unit,
    val showControls: () -> Unit,
    val toggleMoreOptions: () -> Unit,
    val toggleRecord: () -> Unit,
)

@Composable
fun RecordButton(
    isRecording: Boolean,
    elapsedMs: Long,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    val label = when {
        isRecording && compact -> "■  Stop video  ${Format.duration(elapsedMs)}"
        isRecording -> "■  STOP VIDEO RECORDING   ${Format.duration(elapsedMs)}"
        compact -> "●  Start video recording"
        else -> "●  START VIDEO RECORDING"
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = if (compact) 52.dp else 60.dp),
        shape = RoundedCornerShape(18.dp),
        border = if (isRecording) BorderStroke(2.dp, NP.Red) else null,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isRecording) Color(0xFF2A0D11) else NP.Red,
            contentColor = if (isRecording) NP.Red else Color.White,
            disabledContainerColor = NP.SurfaceHigh,
            disabledContentColor = NP.Faint,
        ),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = if (compact) 0.2.sp else 1.sp,
                fontSize = if (compact) 15.sp else 17.sp,
            ),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun ControlPanel(
    settings: PrompterSettings,
    playing: Boolean,
    isRecording: Boolean,
    elapsedMs: Long,
    canRecord: Boolean,
    currentIndex: Int,
    total: Int,
    actions: PrompterActions,
    modifier: Modifier = Modifier,
) {
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.55f).dp
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = NP.Surface,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
        border = BorderStroke(1.dp, NP.Outline),
    ) {
        Column(
            Modifier
                .heightIn(max = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (settings.cameraEnabled) {
                RecordButton(
                    isRecording = isRecording,
                    elapsedMs = elapsedMs,
                    enabled = canRecord || isRecording,
                    onClick = actions.toggleRecord,
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                // Camera was turned off (e.g. from the permission card): never leave
                // the user with no way back to video — one tap re-enables it.
                SecondaryButton(
                    "🎥  Turn camera ON — film video",
                    onClick = actions.toggleCamera,
                    modifier = Modifier.fillMaxWidth(),
                    minHeight = 60.dp,
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                PrimaryButton(
                    if (playing) "❚❚  Pause" else "▶  Play",
                    onClick = actions.togglePlay,
                    modifier = Modifier.weight(1.25f),
                    minHeight = 54.dp,
                )
                SecondaryButton("Previous", onClick = actions.previous, modifier = Modifier.weight(1f), minHeight = 54.dp, horizontalPadding = 4.dp)
                SecondaryButton("Next", onClick = actions.next, modifier = Modifier.weight(0.8f), minHeight = 54.dp, horizontalPadding = 4.dp)
                SecondaryButton("Restart", onClick = actions.restart, modifier = Modifier.weight(0.95f), minHeight = 54.dp, horizontalPadding = 4.dp)
            }

            StepperRow(
                label = "Scroll speed",
                value = settings.speed,
                range = PrompterLimits.SPEED_MIN..PrompterLimits.SPEED_MAX,
                onStep = actions.stepSpeed,
                onSet = actions.setSpeed,
                minusDescription = "Slower by 1",
                plusDescription = "Faster by 1",
            )

            if (settings.moreOptionsOpen) {
                StepperRow(
                    label = "Text size",
                    value = settings.fontSize,
                    range = PrompterLimits.FONT_MIN..PrompterLimits.FONT_MAX,
                    onStep = actions.stepFont,
                    onSet = actions.setFont,
                    minusDescription = "Smaller text by 1",
                    plusDescription = "Bigger text by 1",
                )
                OptionChips(settings, isRecording, actions)
                SegmentedToggle(
                    label = "Script position",
                    options = listOf("Top of screen", "Bottom of screen"),
                    selectedIndex = if (settings.scriptOnTop) 0 else 1,
                    onSelect = { actions.setScriptOnTop(it == 0) },
                    enabled = !isRecording,
                )
                SegmentedToggle(
                    label = "Camera preview",
                    options = listOf("Above the script", "Below the script"),
                    selectedIndex = if (settings.cameraAbove) 0 else 1,
                    onSelect = { actions.setCameraAbove(it == 0) },
                    enabled = !isRecording,
                )
                if (isRecording) {
                    Text(
                        "Layout and camera options are locked while recording.",
                        style = MaterialTheme.typography.bodySmall,
                        color = NP.Faint,
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                QuietButton(
                    if (settings.moreOptionsOpen) "Fewer options ▴" else "More options ▾",
                    onClick = actions.toggleMoreOptions,
                    tint = NP.Gold,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "¶ ${currentIndex + 1} / $total",
                    style = MaterialTheme.typography.labelMedium,
                    color = NP.Faint,
                )
                QuietButton("Hide controls", onClick = actions.hideControls, tint = NP.Text)
            }
        }
    }
}

@Composable
private fun StepperRow(
    label: String,
    value: Int,
    range: IntRange,
    onStep: (Int) -> Unit,
    onSet: (Int) -> Unit,
    minusDescription: String,
    plusDescription: String,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = NP.Muted)
            Spacer(Modifier.weight(1f))
            Text("$value", style = MaterialTheme.typography.titleMedium, color = NP.Gold)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            StepButton("−1", minusDescription, enabled = value > range.first) { onStep(-1) }
            Slider(
                value = value.toFloat(),
                onValueChange = { onSet(it.roundToInt()) },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                colors = SliderDefaults.colors(
                    thumbColor = NP.Gold,
                    activeTrackColor = NP.Gold,
                    inactiveTrackColor = NP.SurfaceHigher,
                ),
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
            )
            StepButton("+1", plusDescription, enabled = value < range.last) { onStep(1) }
        }
    }
}

@Composable
private fun StepButton(text: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(width = 56.dp, height = 48.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(NP.SurfaceHigh)
            .border(1.dp, NP.Outline, RoundedCornerShape(14.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = if (enabled) NP.Text else NP.Faint,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OptionChips(settings: PrompterSettings, isRecording: Boolean, actions: PrompterActions) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        ToggleChip("Mirror text", settings.mirror, onClick = actions.toggleMirror)
        ToggleChip("Full screen", settings.fullscreen, onClick = actions.toggleFullscreen)
        ToggleChip("Camera", settings.cameraEnabled, enabled = !isRecording, onClick = actions.toggleCamera)
        if (settings.cameraEnabled) {
            ActionChip(
                if (settings.frontCamera) "Switch to back camera" else "Switch to front camera",
                enabled = !isRecording,
                onClick = actions.switchCamera,
            )
        }
    }
}

@Composable
private fun ToggleChip(label: String, on: Boolean, enabled: Boolean = true, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .heightIn(min = 44.dp)
            .widthIn(min = 64.dp)
            .clip(shape)
            .background(if (on) NP.Gold.copy(alpha = 0.16f) else NP.SurfaceHigh)
            .border(1.dp, if (on) NP.Gold else NP.Outline, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            "$label: ${if (on) "On" else "Off"}",
            style = MaterialTheme.typography.labelLarge,
            color = when {
                !enabled -> NP.Faint
                on -> NP.Gold
                else -> NP.Text
            },
        )
    }
}

@Composable
private fun ActionChip(label: String, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Row(
        Modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(NP.SurfaceHigh)
            .border(1.dp, NP.Outline, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (enabled) NP.Text else NP.Faint,
        )
    }
}

/** What stays on screen when the controls are hidden. */
@Composable
fun MiniBar(
    playing: Boolean,
    cameraEnabled: Boolean,
    isRecording: Boolean,
    elapsedMs: Long,
    canRecord: Boolean,
    actions: PrompterActions,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .fillMaxWidth()
            .background(Color.Black)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SecondaryButton("Show controls", onClick = actions.showControls, minHeight = 52.dp, horizontalPadding = 10.dp)
        PrimaryButton(
            if (playing) "❚❚ Pause" else "▶ Play",
            onClick = actions.togglePlay,
            minHeight = 52.dp,
            modifier = Modifier.weight(1f),
        )
        if (cameraEnabled) {
            RecordButton(
                isRecording = isRecording,
                elapsedMs = elapsedMs,
                enabled = canRecord || isRecording,
                onClick = actions.toggleRecord,
                compact = true,
                modifier = Modifier.weight(1.4f),
            )
        }
    }
}
