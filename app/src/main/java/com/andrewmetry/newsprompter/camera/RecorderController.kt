package com.andrewmetry.newsprompter.camera

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.os.Environment
import android.util.Log
import android.view.Surface
import androidx.camera.core.AspectRatio
import androidx.camera.core.CameraSelector
import androidx.camera.core.resolutionselector.AspectRatioStrategy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FallbackStrategy
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import com.andrewmetry.newsprompter.AppGraph
import com.andrewmetry.newsprompter.upload.UploadScheduler
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

sealed interface RecorderEvent {
    data class Saved(val recordingId: String) : RecorderEvent
    data class Failed(val message: String) : RecorderEvent
}

/**
 * Owns the CameraX preview + video recorder for the prompter screen.
 * Finished videos are written to app-specific storage, registered in "My recordings"
 * and queued for upload — even if the screen has already been left.
 */
class RecorderController(context: Context) {
    private val appContext = context.applicationContext

    var isRecording by mutableStateOf(false)
        private set
    var elapsedMs by mutableLongStateOf(0L)
        private set
    var cameraReady by mutableStateOf(false)
        private set
    var cameraError by mutableStateOf<String?>(null)
        private set

    private val _events = MutableSharedFlow<RecorderEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<RecorderEvent> = _events.asSharedFlow()

    private var provider: ProcessCameraProvider? = null
    private var videoCapture: VideoCapture<Recorder>? = null
    private var activeRecording: Recording? = null
    private var boundFront: Boolean = true

    suspend fun bind(owner: LifecycleOwner, previewView: PreviewView, front: Boolean) {
        if (isRecording) return
        cameraReady = false
        cameraError = null
        try {
            val cameraProvider = provider ?: awaitProvider().also { provider = it }
            // Preview and video both use the camera's native 16:9 stream. In the portrait-locked
            // app that is a 9:16 picture, shown in a 9:16 box → no stretching and no cropping.
            val rotation = previewView.display?.rotation ?: Surface.ROTATION_0
            val preview = Preview.Builder()
                .setResolutionSelector(
                    ResolutionSelector.Builder()
                        .setAspectRatioStrategy(AspectRatioStrategy.RATIO_16_9_FALLBACK_AUTO_STRATEGY)
                        .build()
                )
                .setTargetRotation(rotation)
                .build()
                .also { it.setSurfaceProvider(previewView.surfaceProvider) }
            val recorder = Recorder.Builder()
                .setAspectRatio(AspectRatio.RATIO_16_9)
                .setQualitySelector(
                    QualitySelector.from(
                        Quality.FHD,
                        FallbackStrategy.lowerQualityOrHigherThan(Quality.FHD),
                    )
                )
                .build()
            val capture = VideoCapture.Builder(recorder).setTargetRotation(rotation).build()

            val wantFront = front && cameraProvider.hasCameraSafe(CameraSelector.DEFAULT_FRONT_CAMERA)
            val selector = when {
                wantFront -> CameraSelector.DEFAULT_FRONT_CAMERA
                cameraProvider.hasCameraSafe(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                cameraProvider.hasCameraSafe(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                else -> {
                    cameraError = "No camera was found on this device."
                    return
                }
            }
            boundFront = selector == CameraSelector.DEFAULT_FRONT_CAMERA
            cameraProvider.unbindAll()
            cameraProvider.bindToLifecycle(owner, selector, preview, capture)
            videoCapture = capture
            cameraReady = true
        } catch (e: Exception) {
            Log.e(TAG, "Camera bind failed", e)
            cameraError = "The camera couldn't start. Close other camera apps and try again."
        }
    }

    fun unbind() {
        stop()
        runCatching { provider?.unbindAll() }
        videoCapture = null
        cameraReady = false
    }

    @SuppressLint("MissingPermission") // checked explicitly right before use
    fun start(scriptTitle: String, assignmentId: String?) {
        val capture = videoCapture ?: return
        if (isRecording) return
        val createdAt = System.currentTimeMillis()
        val file = File(recordingsDir(appContext), "NewsPrompter_${fileStamp(createdAt)}.mp4")
        var pending = capture.output.prepareRecording(appContext, FileOutputOptions.Builder(file).build())
        val micGranted = ContextCompat.checkSelfPermission(appContext, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        if (micGranted) pending = pending.withAudioEnabled()

        val front = boundFront
        elapsedMs = 0L
        isRecording = true
        activeRecording = pending.start(ContextCompat.getMainExecutor(appContext)) { event ->
            when (event) {
                is VideoRecordEvent.Status -> {
                    elapsedMs = event.recordingStats.recordedDurationNanos / 1_000_000L
                }
                is VideoRecordEvent.Finalize -> {
                    isRecording = false
                    activeRecording = null
                    val durationMs = event.recordingStats.recordedDurationNanos / 1_000_000L
                    val usable = file.exists() && file.length() > 0 &&
                        event.error != VideoRecordEvent.Finalize.ERROR_NO_VALID_DATA &&
                        event.error != VideoRecordEvent.Finalize.ERROR_ENCODING_FAILED &&
                        event.error != VideoRecordEvent.Finalize.ERROR_INVALID_OUTPUT_OPTIONS
                    if (usable) {
                        AppGraph.appScope.launch {
                            val saved = AppGraph.recordings.addNew(
                                file = file,
                                createdAt = createdAt,
                                durationMs = durationMs,
                                scriptTitle = scriptTitle,
                                assignmentId = assignmentId,
                                frontCamera = front,
                            )
                            UploadScheduler.enqueue(appContext, saved.id)
                            _events.tryEmit(RecorderEvent.Saved(saved.id))
                        }
                    } else {
                        runCatching { file.delete() }
                        Log.w(TAG, "Recording failed, error=${event.error}", event.cause)
                        _events.tryEmit(
                            RecorderEvent.Failed(
                                if (event.error == VideoRecordEvent.Finalize.ERROR_INSUFFICIENT_STORAGE)
                                    "The phone is out of storage, so the video couldn't be saved."
                                else "The recording couldn't be saved. Please try again."
                            )
                        )
                    }
                }
                else -> Unit
            }
        }
    }

    fun stop() {
        activeRecording?.stop()
    }

    private suspend fun awaitProvider(): ProcessCameraProvider =
        suspendCancellableCoroutine { cont ->
            val future = ProcessCameraProvider.getInstance(appContext)
            future.addListener({
                try {
                    cont.resume(future.get())
                } catch (e: Exception) {
                    cont.resumeWithException(e)
                }
            }, ContextCompat.getMainExecutor(appContext))
        }

    private fun ProcessCameraProvider.hasCameraSafe(selector: CameraSelector): Boolean =
        runCatching { hasCamera(selector) }.getOrDefault(false)

    companion object {
        private const val TAG = "Recorder"

        fun recordingsDir(context: Context): File {
            val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES)
                ?: File(context.filesDir, "Movies")
            return File(base, "recordings").apply { mkdirs() }
        }

        private fun fileStamp(time: Long): String =
            SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date(time))
    }
}
