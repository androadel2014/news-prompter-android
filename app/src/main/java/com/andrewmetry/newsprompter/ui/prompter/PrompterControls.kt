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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import com.andrewmetry.newsprompter.ui.components.forContent
import com.andrewmetry.newsprompter.ui.theme.NP
import com.andrewmetry.newsprompter.util.Format
import kotlin.math.roundToInt

/** One entry in the script picker. */
data class PickerItem(val kind: String, val id: String, val title: String, val subtitle: String? = null)

/** Every control on the prompter screen, as plain callbacks. */
class PrompterActions(
    val back: () -> Unit,
    val pickScript: (PickerItem) -> Unit,
    val togglePlay: () -> Unit,
    val restart: () -> Unit,
    val previous: () -> Unit,
    val next: () -> Unit,
    /** Adds exactly the given amount (the steppers always pass −1 or +1). */
    val stepSpeed: (Int) -> Unit,
    val setSpeed: (Int) -> Unit,
    val stepFont: (Int) -> Unit,
    val setFont: (Int) -> Unit,
    val toggleMirror: () -> Unit,
    val toggleFullscreen: () -> Unit,
    val toggleKeepAwake: () -> Unit,
    val toggleCamera: () -> Unit,
    val switchCamera: () -> Unit,
    val setCameraAbove: (Boolean) -> Unit,
    val hideControls: () -> Unit,
    val showControls: () -> Unit,
    val toggleRecord: () -> Unit,
)

@Composable
fun RecordButton(
    isRecording: Boolean,
    elapsedMs: Long,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = if (isRecording) "■  STOP VIDEO RECORDING   ${Format.duration(elapsedMs)}" else "●  START VIDEO RECORDING"
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.heightIn(min = 56.dp),
        shape = RoundedCornerShape(16.dp),
        border = if (isRecording) BorderStroke(2.dp, NP.Red) else null,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isRecording) Color(0xFF2A0D11) else NP.Red,
            contentColor = if (isRecording) NP.Red else Color.White,
            disabledContainerColor = NP.SurfaceHigh,
            disabledContentColor = NP.Faint,
        ),
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.ExtraBold, letterSpacing = 0.6.sp, fontSize = 16.sp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * The control bar — same controls as teleprompter-v5.html's #bar, in the same spirit
 * (script picker, play, prev/next, restart, speed, font, mirror, fullscreen, screen-awake,
 * hide bar) plus the camera controls.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ControlPanel(
    settings: PrompterSettings,
    title: String,
    pickerItems: List<PickerItem>,
    selectedKey: String,
    playing: Boolean,
    awakeNow: Boolean,
    isRecording: Boolean,
    elapsedMs: Long,
    canRecord: Boolean,
    currentIndex: Int,
    total: Int,
    actions: PrompterActions,
    modifier: Modifier = Modifier,
) {
    val maxHeight = (LocalConfiguration.current.screenHeightDp * 0.48f).dp
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = Color(0xF00A0A12),
        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
        border = BorderStroke(1.dp, Color(0xFFC8A415).copy(alpha = 0.6f)),
    ) {
        Column(
            Modifier
                .heightIn(max = maxHeight)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            // 1. Back + script picker
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                QuietButton("‹ Back", onClick = actions.back, tint = NP.Text)
                ScriptPicker(
                    title = title,
                    items = pickerItems,
                    selectedKey = selectedKey,
                    enabled = !isRecording,
                    onPick = actions.pickScript,
                    modifier = Modifier.weight(1f),
                )
            }

            // Camera position — always visible, applies instantly
            if (settings.cameraEnabled) {
                SegmentedToggle(
                    label = "Camera position",
                    options = listOf("Camera above script", "Camera below script"),
                    selectedIndex = if (settings.cameraAbove) 0 else 1,
                    onSelect = { actions.setCameraAbove(it == 0) },
                    enabled = !isRecording,
                )
                RecordButton(
                    isRecording = isRecording,
                    elapsedMs = elapsedMs,
                    enabled = canRecord || isRecording,
                    onClick = actions.toggleRecord,
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            // 2–4. Play / previous paragraph / next paragraph / restart
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                PrimaryButton(
                    if (playing) "⏸ Pause" else "▶ Play",
                    onClick = actions.togglePlay,
                    modifier = Modifier.weight(1.15f),
                    minHeight = 52.dp,
                )
                SecondaryButton("⏮ Prev", onClick = actions.previous, modifier = Modifier.weight(1f), minHeight = 52.dp, horizontalPadding = 4.dp)
                SecondaryButton("Next ⏭", onClick = actions.next, modifier = Modifier.weight(1f), minHeight = 52.dp, horizontalPadding = 4.dp)
                SecondaryButton("↺ Restart", onClick = actions.restart, modifier = Modifier.weight(1.1f), minHeight = 52.dp, horizontalPadding = 4.dp)
            }

            // 5. Speed 5–220, default 38, ±1
            StepperRow(
                label = "Speed",
                value = settings.speed,
                range = PrompterLimits.SPEED_MIN..PrompterLimits.SPEED_MAX,
                onStep = actions.stepSpeed,
                onSet = actions.setSpeed,
                minusDescription = "Slower by 1",
                plusDescription = "Faster by 1",
            )
            // 6. Font 26–80, default 44, ±1
            StepperRow(
                label = "Font size",
                value = settings.fontSize,
                range = PrompterLimits.FONT_MIN..PrompterLimits.FONT_MAX,
                onStep = actions.stepFont,
                onSet = actions.setFont,
                minusDescription = "Smaller text by 1",
                plusDescription = "Bigger text by 1",
            )

            // 9–12. Mirror, fullscreen, screen awake, camera, hide bar
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                ToggleChip("🪞 Mirror", settings.mirror, onClick = actions.toggleMirror)
                ToggleChip("⛶ Full screen", settings.fullscreen, onClick = actions.toggleFullscreen)
                ToggleChip(
                    "🔆 Screen awake",
                    settings.keepAwake,
                    onClick = actions.toggleKeepAwake,
                    note = if (!settings.keepAwake && awakeNow) "on while playing/recording" else null,
                )
                ToggleChip("🎥 Camera", settings.cameraEnabled, enabled = !isRecording, onClick = actions.toggleCamera)
                if (settings.cameraEnabled) {
                    ActionChip(
                        if (settings.frontCamera) "Switch to back camera" else "Switch to front camera",
                        enabled = !isRecording,
                        onClick = actions.switchCamera,
                    )
                }
                ActionChip("Hide controls", enabled = true, onClick = actions.hideControls)
            }

            val state = if (playing) "Scrolling" else "Paused"
            Text(
                "Paragraph ${currentIndex + 1} of $total · $state · Drag the text anytime, or tap a paragraph to start there",
                style = MaterialTheme.typography.bodySmall,
                color = NP.Faint,
            )
        }
    }
}

@Composable
private fun ScriptPicker(
    title: String,
    items: List<PickerItem>,
    selectedKey: String,
    enabled: Boolean,
    onPick: (PickerItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF1A1A2A))
                .border(1.dp, Color(0xFFC8A415), RoundedCornerShape(12.dp))
                .clickable(enabled = enabled) { menuOpen = true }
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                title.ifBlank { "Choose a script" },
                style = MaterialTheme.typography.titleSmall.forContent(title),
                color = if (enabled) NP.Text else NP.Faint,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(8.dp))
            Text("▾ Change", style = MaterialTheme.typography.labelMedium, color = NP.Gold)
        }
        DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            containerColor = NP.SurfaceHigh,
        ) {
            val scripts = items.filter { it.kind == "script" }
            val assignments = items.filter { it.kind != "script" }
            PickerHeader("Scripts")
            if (scripts.isEmpty()) PickerEmpty("No saved scripts")
            scripts.forEach { item -> PickerRow(item, "${item.kind}:${item.id}" == selectedKey) { menuOpen = false; onPick(item) } }
            HorizontalDivider(color = NP.Outline, modifier = Modifier.padding(vertical = 4.dp))
            PickerHeader("Assignments")
            if (assignments.isEmpty()) PickerEmpty("No assignments yet")
            assignments.forEach { item -> PickerRow(item, "${item.kind}:${item.id}" == selectedKey) { menuOpen = false; onPick(item) } }
        }
    }
}

@Composable
private fun PickerHeader(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = NP.Gold,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
    )
}

@Composable
private fun PickerEmpty(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = NP.Faint, modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp))
}

@Composable
private fun PickerRow(item: PickerItem, selected: Boolean, onClick: () -> Unit) {
    DropdownMenuItem(
        text = {
            Column(Modifier.widthIn(max = 300.dp)) {
                Text(
                    (if (selected) "✓ " else "") + item.title,
                    style = MaterialTheme.typography.bodyLarge.forContent(item.title),
                    color = if (selected) NP.Gold else NP.Text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth(),
                )
                item.subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = NP.Faint) }
            }
        },
        onClick = onClick,
        modifier = Modifier.heightIn(min = 48.dp),
    )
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
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = NP.Muted, modifier = Modifier.widthIn(min = 64.dp))
        StepButton("➖", minusDescription, enabled = value > range.first) { onStep(-1) }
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
                .padding(horizontal = 6.dp),
        )
        StepButton("➕", plusDescription, enabled = value < range.last) { onStep(1) }
        Text(
            "$value",
            style = MaterialTheme.typography.titleMedium,
            color = NP.Gold,
            modifier = Modifier
                .padding(start = 8.dp)
                .widthIn(min = 32.dp),
        )
    }
}

@Composable
private fun StepButton(text: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        Modifier
            .size(width = 48.dp, height = 46.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF1A1A2A))
            .border(1.dp, if (enabled) Color(0xFFC8A415) else NP.Outline, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 16.sp, color = if (enabled) NP.Text else NP.Faint)
    }
}

/** A toggle whose label always shows its state, e.g. "🔆 Screen awake: Off". */
@Composable
private fun ToggleChip(label: String, on: Boolean, enabled: Boolean = true, note: String? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Column(
        Modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(if (on) NP.Gold.copy(alpha = 0.16f) else Color(0xFF1A1A2A))
            .border(1.dp, if (on) NP.Gold else NP.Outline, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.Center,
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
        if (note != null) Text(note, style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp), color = NP.Faint)
    }
}

@Composable
private fun ActionChip(label: String, enabled: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .clip(shape)
            .background(Color(0xFF1A1A2A))
            .border(1.dp, NP.Outline, shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = if (enabled) NP.Text else NP.Faint)
    }
}

/** What stays on screen when the control bar is hidden: a small way back, plus play and record. */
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
    Column(
        modifier
            .fillMaxWidth()
            .background(Color.Black)
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            SecondaryButton("Show controls", onClick = actions.showControls, minHeight = 48.dp, horizontalPadding = 12.dp)
            PrimaryButton(
                if (playing) "⏸ Pause" else "▶ Play",
                onClick = actions.togglePlay,
                minHeight = 48.dp,
                modifier = Modifier.weight(1f),
            )
        }
        if (cameraEnabled) {
            RecordButton(
                isRecording = isRecording,
                elapsedMs = elapsedMs,
                enabled = canRecord || isRecording,
                onClick = actions.toggleRecord,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
