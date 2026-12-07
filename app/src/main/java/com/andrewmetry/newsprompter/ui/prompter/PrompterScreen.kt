package com.andrewmetry.newsprompter.ui.prompter

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.andrewmetry.newsprompter.AppGraph
import com.andrewmetry.newsprompter.camera.RecorderController
import com.andrewmetry.newsprompter.camera.RecorderEvent
import com.andrewmetry.newsprompter.cloud.CloudConfig
import com.andrewmetry.newsprompter.cloud.CloudSync
import com.andrewmetry.newsprompter.data.PrompterLimits
import com.andrewmetry.newsprompter.data.TextTools
import com.andrewmetry.newsprompter.ui.Routes
import com.andrewmetry.newsprompter.ui.components.ConfirmDialog
import com.andrewmetry.newsprompter.ui.components.EmptyState
import com.andrewmetry.newsprompter.ui.components.QuietButton
import com.andrewmetry.newsprompter.ui.components.StatusPill
import com.andrewmetry.newsprompter.ui.components.forContent
import com.andrewmetry.newsprompter.ui.theme.NP
import com.andrewmetry.newsprompter.util.OnResume
import com.andrewmetry.newsprompter.util.findActivity
import com.andrewmetry.newsprompter.util.hasPermission
import com.andrewmetry.newsprompter.util.openAppSettings
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Auto-scroll speed: 1 unit = 1 dp per second (so the default 38 moves the text 38 dp/s).
 * This is the single constant to tune if the feel must match the web prompter more exactly.
 */
private const val SPEED_DP_PER_SECOND_PER_UNIT = 1.0f

@Composable
fun PrompterScreen(
    kind: String,
    id: String,
    onBack: () -> Unit,
    onOpenRecordings: () -> Unit,
) {
    val isAssignment = kind == Routes.KIND_ASSIGNMENT
    val scripts by AppGraph.scripts.items.collectAsState()
    val assignments by AppGraph.assignments.items.collectAsState()
    val script = if (!isAssignment) scripts.firstOrNull { it.id == id } else null
    val assignment = if (isAssignment) assignments.firstOrNull { it.id == id } else null
    val title = script?.title ?: assignment?.headline ?: ""
    val body = script?.body ?: assignment?.script

    var loadError by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }

    if (isAssignment) {
        LaunchedEffect(id, attempt) {
            AppGraph.assignments.markOpened(id)
            if (AppGraph.assignments.get(id)?.script != null) return@LaunchedEffect
            loadError = null
            val result = runCatching { CloudSync.fetchAssignment(id) }
            val fetched = result.getOrNull()
            if (fetched != null) {
                AppGraph.assignments.receive(fetched.id, fetched.headline, fetched.script, fetched.createdAt)
            }
            if (fetched?.script == null) {
                loadError = when {
                    !CloudConfig.isConfigured(AppGraph.app) ->
                        "Cloud isn't connected in this build yet, so the script can't be downloaded."
                    result.isFailure -> CloudSync.friendlyMessage(result.exceptionOrNull()!!)
                    else -> "This assignment wasn't found. Your assistant may have deleted it."
                }
            }
        }
    }

    when {
        body != null -> PrompterContent(
            title = title,
            body = body,
            assignmentId = if (isAssignment) id else null,
            onBack = onBack,
            onOpenRecordings = onOpenRecordings,
        )
        !isAssignment -> CenteredMessage(onBack) {
            EmptyState(
                title = "Script not found",
                message = "This script was deleted from the phone.",
                actionLabel = "Back",
                onAction = onBack,
            )
        }
        loadError != null -> CenteredMessage(onBack) {
            EmptyState(
                title = "Couldn't load the script",
                message = loadError!!,
                glyph = "!",
                actionLabel = "Try again",
                onAction = { attempt++ },
            )
        }
        else -> CenteredMessage(onBack) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = NP.Gold)
                Spacer(Modifier.height(16.dp))
                Text(
                    if (assignment != null) "Loading “${assignment.headline}”…" else "Loading the script…",
                    style = MaterialTheme.typography.bodyLarge,
                    color = NP.Muted,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun CenteredMessage(onBack: () -> Unit, content: @Composable () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .background(NP.Background)
            .safeDrawingPadding()
    ) {
        QuietButton("‹ Back", onClick = onBack, tint = NP.Text, modifier = Modifier.padding(8.dp))
        Box(
            Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center,
        ) { content() }
    }
}

@Composable
private fun PrompterContent(
    title: String,
    body: String,
    assignmentId: String?,
    onBack: () -> Unit,
    onOpenRecordings: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current.density
    val snackbar = remember { SnackbarHostState() }
    val settings by AppGraph.settings.state.collectAsState()

    val paragraphs = remember(body) {
        TextTools.paragraphs(body).ifEmpty { listOf("(This script is empty — add text in the editor.)") }
    }
    val scrollState = rememberScrollState()
    val tops = remember(paragraphs) {
        mutableStateListOf<Float>().apply { repeat(paragraphs.size) { add(Float.NaN) } }
    }
    var viewportPx by remember { mutableFloatStateOf(0f) }
    var playing by remember { mutableStateOf(false) }
    var jumping by remember { mutableStateOf(false) }
    var fontAnchor by remember { mutableStateOf<Int?>(null) }

    // The paragraph whose top has crossed the reading guide (38% down the script area).
    val currentIndex by remember(paragraphs) {
        derivedStateOf {
            val line = scrollState.value + viewportPx * PrompterLimits.GUIDE_FRACTION + 2f
            var index = 0
            for (i in tops.indices) {
                val top = tops[i]
                if (!top.isNaN() && top <= line) index = i
            }
            index
        }
    }

    // ── Keep the screen awake for as long as the prompter is open ──
    DisposableEffect(view) {
        view.keepScreenOn = true
        onDispose { view.keepScreenOn = false }
    }

    // ── Fullscreen: hide status + navigation bars (swipe to peek) ──
    val activity = remember(context) { context.findActivity() }
    DisposableEffect(settings.fullscreen, activity) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        if (settings.fullscreen) {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller?.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }

    // ── Smooth, frame-based auto-scroll ──
    val speed by rememberUpdatedState(settings.speed)
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var lastFrame = -1L
        while (isActive && playing) {
            val now = withFrameNanos { it }
            if (lastFrame > 0 && !jumping) {
                val dt = ((now - lastFrame) / 1_000_000_000f).coerceAtMost(0.1f)
                scrollState.dispatchRawDelta(speed * SPEED_DP_PER_SECOND_PER_UNIT * density * dt)
                if (scrollState.maxValue in 1..scrollState.value) playing = false
            }
            lastFrame = now
        }
    }

    // ── Keep the same paragraph on the guide when the text size changes ──
    LaunchedEffect(settings.fontSize) {
        val anchor = fontAnchor ?: return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        val top = tops.getOrNull(anchor)
        if (top != null && !top.isNaN()) {
            val target = (top - viewportPx * PrompterLimits.GUIDE_FRACTION).roundToInt().coerceAtLeast(0)
            scrollState.scrollTo(target)
        }
        fontAnchor = null
    }

    fun jumpTo(index: Int) {
        val i = index.coerceIn(0, paragraphs.lastIndex)
        val top = tops.getOrNull(i) ?: return
        if (top.isNaN()) return
        val target = (top - viewportPx * PrompterLimits.GUIDE_FRACTION).roundToInt().coerceAtLeast(0)
        scope.launch {
            jumping = true
            try {
                scrollState.animateScrollTo(target, tween(420, easing = FastOutSlowInEasing))
            } finally {
                jumping = false
            }
        }
    }

    // ── Camera + recording ──
    val recorder = remember { RecorderController(context) }
    var cameraGranted by remember { mutableStateOf(context.hasPermission(Manifest.permission.CAMERA)) }
    var micGranted by remember { mutableStateOf(context.hasPermission(Manifest.permission.RECORD_AUDIO)) }
    var askedCamera by rememberSaveable { mutableStateOf(false) }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        cameraGranted = context.hasPermission(Manifest.permission.CAMERA)
        micGranted = context.hasPermission(Manifest.permission.RECORD_AUDIO)
        askedCamera = true
    }
    OnResume {
        cameraGranted = context.hasPermission(Manifest.permission.CAMERA)
        micGranted = context.hasPermission(Manifest.permission.RECORD_AUDIO)
    }
    DisposableEffect(recorder) {
        onDispose { recorder.stop() }
    }
    LaunchedEffect(recorder) {
        recorder.events.collect { event ->
            when (event) {
                is RecorderEvent.Saved -> {
                    val result = snackbar.showSnackbar(
                        message = "Recording saved — it's uploading to your assistant.",
                        actionLabel = "View recordings",
                        duration = SnackbarDuration.Long,
                    )
                    if (result == SnackbarResult.ActionPerformed) onOpenRecordings()
                }
                is RecorderEvent.Failed -> snackbar.showSnackbar(event.message)
            }
        }
    }

    var confirmLeave by remember { mutableStateOf(false) }
    fun requestBack() {
        if (recorder.isRecording) confirmLeave = true else onBack()
    }
    BackHandler(enabled = recorder.isRecording) { confirmLeave = true }
    BackHandler(enabled = !recorder.isRecording && settings.controlsHidden) {
        AppGraph.settings.update { it.copy(controlsHidden = false) }
    }

    val canRecord = settings.cameraEnabled && cameraGranted && recorder.cameraReady

    val actions = PrompterActions(
        togglePlay = {
            if (!playing && scrollState.maxValue in 1..scrollState.value) {
                scope.launch { scrollState.scrollTo(0) }
            }
            playing = !playing
        },
        restart = {
            scope.launch {
                jumping = true
                try {
                    scrollState.animateScrollTo(0, tween(500, easing = FastOutSlowInEasing))
                } finally {
                    jumping = false
                }
            }
        },
        previous = { jumpTo(currentIndex - 1) },
        next = { jumpTo(currentIndex + 1) },
        stepSpeed = { delta -> AppGraph.settings.update { it.copy(speed = it.speed + delta) } },
        setSpeed = { value -> AppGraph.settings.update { it.copy(speed = value) } },
        stepFont = { delta ->
            if (fontAnchor == null) fontAnchor = currentIndex
            AppGraph.settings.update { it.copy(fontSize = it.fontSize + delta) }
        },
        setFont = { value ->
            if (fontAnchor == null) fontAnchor = currentIndex
            AppGraph.settings.update { it.copy(fontSize = value) }
        },
        toggleMirror = { AppGraph.settings.update { it.copy(mirror = !it.mirror) } },
        toggleFullscreen = { AppGraph.settings.update { it.copy(fullscreen = !it.fullscreen) } },
        toggleCamera = {
            if (!recorder.isRecording) AppGraph.settings.update { it.copy(cameraEnabled = !it.cameraEnabled) }
        },
        switchCamera = {
            if (!recorder.isRecording) AppGraph.settings.update { it.copy(frontCamera = !it.frontCamera) }
        },
        setScriptOnTop = { top -> AppGraph.settings.update { it.copy(scriptOnTop = top) } },
        setCameraAbove = { above -> AppGraph.settings.update { it.copy(scriptOnTop = !above) } },
        hideControls = { AppGraph.settings.update { it.copy(controlsHidden = true) } },
        showControls = { AppGraph.settings.update { it.copy(controlsHidden = false) } },
        toggleMoreOptions = { AppGraph.settings.update { it.copy(moreOptionsOpen = !it.moreOptionsOpen) } },
        toggleRecord = {
            if (recorder.isRecording) recorder.stop()
            else if (!settings.cameraEnabled) {
                // Camera was off: turn it back on instead of doing nothing.
                AppGraph.settings.update { it.copy(cameraEnabled = true) }
            } else if (!cameraGranted || !micGranted) {
                // No preview / dead button until permission is granted: tapping
                // record asks for it (or opens phone settings if already denied).
                if (askedCamera) context.openAppSettings()
                else permissionLauncher.launch(
                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                )
            } else if (canRecord) recorder.start(scriptTitle = title, assignmentId = assignmentId)
        },
    )

    Scaffold(
        containerColor = NP.PromptBlack,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
    ) { inner ->
        Column(
            Modifier
                .fillMaxSize()
                .padding(inner)
                .safeDrawingPadding()
        ) {
            if (!settings.controlsHidden) {
                TopStrip(
                    title = title,
                    currentIndex = currentIndex,
                    total = paragraphs.size,
                    playing = playing,
                    isAssignment = assignmentId != null,
                    onBack = { requestBack() },
                )
            }

            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                val landscape = maxWidth > maxHeight
                val scriptPane: @Composable (Modifier) -> Unit = { m ->
                    PrompterText(
                        paragraphs = paragraphs,
                        fontSize = settings.fontSize,
                        mirror = settings.mirror,
                        scrollState = scrollState,
                        tops = tops,
                        currentIndex = currentIndex,
                        onViewportHeight = { viewportPx = it },
                        onTapParagraph = { jumpTo(it) },
                        modifier = m,
                    )
                }
                val cameraPane: @Composable (Modifier) -> Unit = { m ->
                    if (cameraGranted) {
                        CameraPane(
                            controller = recorder,
                            front = settings.frontCamera,
                            micGranted = micGranted,
                            onAllowMic = {
                                if (askedCamera) context.openAppSettings()
                                else permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                            },
                            onSwitchCamera = actions.switchCamera,
                            modifier = m,
                        )
                    } else {
                        CameraPermissionCard(
                            askedBefore = askedCamera,
                            onAllow = {
                                permissionLauncher.launch(
                                    arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
                                )
                            },
                            onOpenSettings = { context.openAppSettings() },
                            onTurnCameraOff = actions.toggleCamera,
                            modifier = m,
                        )
                    }
                }

                when {
                    !settings.cameraEnabled -> scriptPane(Modifier.fillMaxSize())
                    landscape -> Row(Modifier.fillMaxSize()) {
                        if (settings.cameraAbove) {
                            cameraPane(Modifier.weight(0.42f).fillMaxHeight().padding(8.dp))
                            scriptPane(Modifier.weight(0.58f).fillMaxHeight())
                        } else {
                            scriptPane(Modifier.weight(0.58f).fillMaxHeight())
                            cameraPane(Modifier.weight(0.42f).fillMaxHeight().padding(8.dp))
                        }
                    }
                    else -> Column(Modifier.fillMaxSize()) {
                        if (settings.cameraAbove) {
                            cameraPane(Modifier.weight(0.4f).fillMaxWidth().padding(8.dp))
                            scriptPane(Modifier.weight(0.6f).fillMaxWidth())
                        } else {
                            scriptPane(Modifier.weight(0.6f).fillMaxWidth())
                            cameraPane(Modifier.weight(0.4f).fillMaxWidth().padding(8.dp))
                        }
                    }
                }
            }

            if (settings.controlsHidden) {
                MiniBar(
                    playing = playing,
                    cameraEnabled = settings.cameraEnabled,
                    isRecording = recorder.isRecording,
                    elapsedMs = recorder.elapsedMs,
                    canRecord = canRecord,
                    actions = actions,
                )
            } else {
                ControlPanel(
                    settings = settings,
                    playing = playing,
                    isRecording = recorder.isRecording,
                    elapsedMs = recorder.elapsedMs,
                    canRecord = canRecord,
                    currentIndex = currentIndex,
                    total = paragraphs.size,
                    actions = actions,
                )
            }
        }
    }

    if (confirmLeave) {
        ConfirmDialog(
            title = "Stop recording and leave?",
            message = "The video you've filmed so far will be saved and uploaded to your assistant.",
            confirmLabel = "Stop and leave",
            dismissLabel = "Keep recording",
            destructive = false,
            onConfirm = {
                confirmLeave = false
                recorder.stop()
                onBack()
            },
            onDismiss = { confirmLeave = false },
        )
    }
}

@Composable
private fun TopStrip(
    title: String,
    currentIndex: Int,
    total: Int,
    playing: Boolean,
    isAssignment: Boolean,
    onBack: () -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .background(NP.Background)
            .padding(start = 4.dp, end = 12.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        QuietButton("‹ Back", onClick = onBack, tint = NP.Text)
        Column(Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium.forContent(title),
                color = NP.Text,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                "Paragraph ${currentIndex + 1} of $total" + if (playing) " · Scrolling" else " · Paused",
                style = MaterialTheme.typography.bodySmall,
                color = if (playing) NP.Gold else NP.Faint,
            )
        }
        if (isAssignment) StatusPill("Assignment", NP.Gold)
    }
}
