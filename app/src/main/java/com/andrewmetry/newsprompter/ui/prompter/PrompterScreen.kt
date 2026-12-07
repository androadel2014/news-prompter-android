package com.andrewmetry.newsprompter.ui.prompter

import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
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
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.andrewmetry.newsprompter.AppGraph
import com.andrewmetry.newsprompter.camera.RecorderController
import com.andrewmetry.newsprompter.camera.RecorderEvent
import com.andrewmetry.newsprompter.drive.DriveSync
import com.andrewmetry.newsprompter.data.PrompterLimits
import com.andrewmetry.newsprompter.data.TextTools
import com.andrewmetry.newsprompter.ui.Routes
import com.andrewmetry.newsprompter.ui.components.ConfirmDialog
import com.andrewmetry.newsprompter.ui.components.EmptyState
import com.andrewmetry.newsprompter.ui.components.QuietButton
import com.andrewmetry.newsprompter.ui.components.rememberDriveSignIn
import com.andrewmetry.newsprompter.ui.theme.NP
import com.andrewmetry.newsprompter.util.Format
import com.andrewmetry.newsprompter.util.OnResume
import com.andrewmetry.newsprompter.util.findActivity
import com.andrewmetry.newsprompter.util.hasPermission
import com.andrewmetry.newsprompter.util.openAppSettings
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun PrompterScreen(
    kind: String,
    id: String,
    onBack: () -> Unit,
    onOpenRecordings: () -> Unit,
) {
    // The script picker switches source in place (HTML: sel.onchange → load()).
    var srcKind by rememberSaveable { mutableStateOf(kind) }
    var srcId by rememberSaveable { mutableStateOf(id) }
    val isAssignment = srcKind == Routes.KIND_ASSIGNMENT

    val scripts by AppGraph.scripts.items.collectAsState()
    val assignments by AppGraph.assignments.items.collectAsState()
    val script = if (!isAssignment) scripts.firstOrNull { it.id == srcId } else null
    val assignment = if (isAssignment) assignments.firstOrNull { it.id == srcId } else null
    val title = script?.title ?: assignment?.headline ?: ""
    val body = script?.body ?: assignment?.script

    val pickerItems = remember(scripts, assignments) {
        scripts.sortedByDescending { it.updatedAt }.map { PickerItem(Routes.KIND_SCRIPT, it.id, it.title) } +
            assignments.filter { !it.hidden }
                .sortedByDescending { it.createdAt ?: it.receivedAt }
                .map {
                    PickerItem(
                        Routes.KIND_ASSIGNMENT, it.id, it.headline,
                        subtitle = (if (it.done) "Filmed (DONE) · " else "") + Format.dateTime(it.createdAt ?: it.receivedAt),
                    )
                }
    }

    var loadError by remember { mutableStateOf<String?>(null) }
    var needsSignIn by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    if (isAssignment) {
        LaunchedEffect(srcId, attempt) {
            AppGraph.assignments.markOpened(srcId)
            if (AppGraph.assignments.get(srcId)?.script != null) return@LaunchedEffect
            loadError = null
            needsSignIn = false
            if (!DriveSync.isSignedIn) {
                needsSignIn = true
                loadError = "This assignment's script is in Google Drive. Sign in with Google to load it."
                return@LaunchedEffect
            }
            val result = DriveSync.refreshAssignments()
            if (AppGraph.assignments.get(srcId)?.script == null) {
                loadError = result.exceptionOrNull()?.let { DriveSync.friendlyMessage(it) }
                    ?: "This assignment isn't in the Drive Assignments folder yet. Tap Try again in a moment."
            }
        }
    }

    val signIn = rememberDriveSignIn { ok, _ -> if (ok) attempt++ }

    when {
        body != null -> PrompterContent(
            sourceKey = "$srcKind:$srcId",
            title = title,
            body = body,
            assignmentId = if (isAssignment) srcId else null,
            pickerItems = pickerItems,
            onPick = { item ->
                srcKind = item.kind
                srcId = item.id
            },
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
                title = if (needsSignIn) "Connect Google Drive" else "Couldn't load the script",
                message = loadError!!,
                glyph = if (needsSignIn) "G" else "!",
                actionLabel = if (needsSignIn) "Sign in with Google" else "Try again",
                onAction = { if (needsSignIn) signIn() else attempt++ },
            )
        }
        else -> CenteredMessage(onBack) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator(color = NP.Gold)
                Spacer(Modifier.height(16.dp))
                Text(
                    if (assignment != null) "Loading “${assignment.headline}” from Google Drive…" else "Loading the script…",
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
    sourceKey: String,
    title: String,
    body: String,
    assignmentId: String?,
    pickerItems: List<PickerItem>,
    onPick: (PickerItem) -> Unit,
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
    var fontAnchor by remember { mutableStateOf<Int?>(null) }

    val guidePx = viewportPx * PrompterLimits.GUIDE_FRACTION
    val jumpOffsetPx = PrompterLimits.JUMP_OFFSET_DP * density
    val tolerancePx = PrompterLimits.CURRENT_TOLERANCE_DP * density

    // HTML currentParaIdx(): last paragraph with offsetTop − guide ≤ scrollTop + 20.
    val currentIndex by remember(paragraphs) {
        derivedStateOf {
            val limit = scrollState.value + viewportPx * PrompterLimits.GUIDE_FRACTION + tolerancePx
            var index = 0
            for (i in tops.indices) {
                val top = tops[i]
                if (!top.isNaN() && top <= limit) index = i
            }
            index
        }
    }

    // HTML load(): a newly picked script starts at the top, paused.
    LaunchedEffect(sourceKey) {
        playing = false
        scrollState.scrollTo(0)
    }

    // HTML goPara(): scrollTop = max(0, offsetTop − guide + 10) — an instant jump.
    fun jumpTo(index: Int) {
        val i = index.coerceIn(0, paragraphs.lastIndex)
        val top = tops.getOrNull(i) ?: return
        if (top.isNaN()) return
        val target = (top - guidePx + jumpOffsetPx).roundToInt().coerceAtLeast(0)
        scope.launch { scrollState.scrollTo(target) }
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
    DisposableEffect(recorder) { onDispose { recorder.stop() } }
    LaunchedEffect(recorder) {
        recorder.events.collect { event ->
            when (event) {
                is RecorderEvent.Saved -> {
                    val message = if (DriveSync.isSignedIn) "Video saved — uploading to Google Drive."
                    else "Video saved on this phone. It uploads once you sign in to Google Drive."
                    val result = snackbar.showSnackbar(message, actionLabel = "View recordings", duration = SnackbarDuration.Long)
                    if (result == SnackbarResult.ActionPerformed) onOpenRecordings()
                }
                is RecorderEvent.Failed -> snackbar.showSnackbar(event.message)
            }
        }
    }

    // ── Screen awake: the toggle (HTML default off) — and ALWAYS while playing or recording ──
    val awakeNow = settings.keepAwake || playing || recorder.isRecording
    DisposableEffect(view, awakeNow) {
        view.keepScreenOn = awakeNow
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

    // ── Auto-scroll: exact port of HTML step(): pos += speed × min(dt, 0.05 s) (CSS px = dp) ──
    val speed by rememberUpdatedState(settings.speed)
    LaunchedEffect(playing) {
        if (!playing) return@LaunchedEffect
        var lastFrame = -1L
        var carry = 0f
        while (isActive && playing) {
            val now = withFrameNanos { it }
            if (lastFrame > 0) {
                val dt = ((now - lastFrame) / 1_000_000_000f).coerceAtMost(PrompterLimits.MAX_FRAME_SECONDS)
                val delta = speed * density * dt + carry
                val consumed = scrollState.dispatchRawDelta(delta)
                carry = (delta - consumed).coerceIn(0f, 1f)
                // HTML: stop when scrollTop ≥ scrollHeight − clientHeight − 2
                if (scrollState.maxValue in 1..(scrollState.value + 2)) playing = false
            }
            lastFrame = now
        }
    }

    // HTML: any manual drag while playing pauses auto-scroll and keeps the new position.
    LaunchedEffect(scrollState) {
        scrollState.interactionSource.interactions.collect { interaction ->
            if (interaction is DragInteraction.Start && playing) playing = false
        }
    }

    // Keep the same paragraph on the guide when the font size changes.
    LaunchedEffect(settings.fontSize) {
        val anchor = fontAnchor ?: return@LaunchedEffect
        withFrameNanos { }
        withFrameNanos { }
        val top = tops.getOrNull(anchor)
        if (top != null && !top.isNaN()) {
            scrollState.scrollTo((top - viewportPx * PrompterLimits.GUIDE_FRACTION + jumpOffsetPx).roundToInt().coerceAtLeast(0))
        }
        fontAnchor = null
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
        back = { requestBack() },
        pickScript = { item -> if (!recorder.isRecording) onPick(item) },
        togglePlay = { playing = !playing },
        restart = { scope.launch { scrollState.scrollTo(0) } }, // HTML: scrollTop = 0, keeps playing state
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
        toggleKeepAwake = { AppGraph.settings.update { it.copy(keepAwake = !it.keepAwake) } },
        toggleCamera = {
            if (!recorder.isRecording) AppGraph.settings.update { it.copy(cameraEnabled = !it.cameraEnabled) }
        },
        switchCamera = {
            if (!recorder.isRecording) AppGraph.settings.update { it.copy(frontCamera = !it.frontCamera) }
        },
        setCameraAbove = { above -> AppGraph.settings.update { it.copy(scriptOnTop = !above) } },
        hideControls = { AppGraph.settings.update { it.copy(controlsHidden = true) } },
        showControls = { AppGraph.settings.update { it.copy(controlsHidden = false) } },
        toggleRecord = {
            if (recorder.isRecording) recorder.stop()
            else if (canRecord) recorder.start(scriptTitle = title, assignmentId = assignmentId)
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
            BoxWithConstraints(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                // Small camera strip (~28% of the area, portrait 9:16 preview); the script gets the rest.
                val stripHeight = (maxHeight * 0.28f).coerceIn(120.dp, 230.dp)
                val strip: @Composable () -> Unit = {
                    CameraStrip(
                        controller = recorder,
                        front = settings.frontCamera,
                        cameraGranted = cameraGranted,
                        micGranted = micGranted,
                        askedBefore = askedCamera,
                        onAllowCamera = {
                            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO))
                        },
                        onAllowMic = {
                            if (askedCamera) context.openAppSettings()
                            else permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
                        },
                        onOpenSettings = { context.openAppSettings() },
                        onSwitchCamera = actions.switchCamera,
                        onTurnCameraOff = actions.toggleCamera,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(stripHeight),
                    )
                }
                Column(Modifier.fillMaxSize()) {
                    if (settings.cameraEnabled && settings.cameraAbove) strip()
                    PrompterText(
                        paragraphs = paragraphs,
                        fontSize = settings.fontSize,
                        mirror = settings.mirror,
                        scrollState = scrollState,
                        tops = tops,
                        currentIndex = currentIndex,
                        onViewportHeight = { viewportPx = it },
                        onTapParagraph = { jumpTo(it) },
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                    )
                    if (settings.cameraEnabled && !settings.cameraAbove) strip()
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
                    title = title,
                    pickerItems = pickerItems,
                    selectedKey = sourceKey,
                    playing = playing,
                    awakeNow = awakeNow,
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
            message = "The video you've filmed so far will be saved and uploaded to Google Drive.",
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
