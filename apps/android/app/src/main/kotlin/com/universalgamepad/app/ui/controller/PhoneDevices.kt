package com.universalgamepad.app.ui.controller

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Matrix
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.util.Base64
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import com.universalgamepad.app.screen.ScreenShareService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

private val PAGE = Modifier.fillMaxSize().padding(start = 12.dp, end = 12.dp, top = 56.dp, bottom = 24.dp)

/** True once the user has allowed [permission]; asks when the screen opens. */
@Composable
private fun allowed(permission: String): Boolean {
    val context = LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED)
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) ask.launch(permission) }
    return granted
}

/** The phone's camera, shown in the PC's phone window (the PC has to say yes first). */
@Composable
fun PhoneCamera(vm: ControllerViewModel) {
    val sharing by ScreenShareService.isSharing.collectAsState()
    var front by remember { mutableStateOf(true) }
    var denied by remember { mutableStateOf(false) }
    val granted = allowed(Manifest.permission.CAMERA)
    Column(modifier = PAGE, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when {
            sharing -> Text("Stop \"Show phone on PC\" first")
            !granted -> Text("Allow the camera to use this")
            denied -> Text("The PC said no. Open this screen again to retry.")
            else -> {
                Text("Press Yes on the PC to see the camera there")
                Button(onClick = { front = !front }) { Text("Switch camera") }
                CameraFeed(front, vm, onDenied = { denied = true }, Modifier.fillMaxWidth().weight(1f))
            }
        }
    }
}

@Composable
private fun CameraFeed(front: Boolean, vm: ControllerViewModel, onDenied: () -> Unit, modifier: Modifier) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val preview = remember { PreviewView(context) }
    AndroidView(factory = { preview }, modifier = modifier)
    // Only leaving the screen ends sharing: switching cameras must not ask the PC again.
    DisposableEffect(Unit) { onDispose { vm.stopCamera() } }
    DisposableEffect(front) {
        val worker = Executors.newSingleThreadExecutor()
        val main = ContextCompat.getMainExecutor(context)
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        val closed = AtomicBoolean(false)
        vm.onCameraDenied { main.execute(onDenied) }
        future.addListener({
            if (closed.get()) return@addListener
            runCatching {
                val cameras = future.get()
                provider = cameras
                val view = Preview.Builder().build().also { it.setSurfaceProvider(preview.surfaceProvider) }
                val frames = ImageAnalysis.Builder()
                    .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                    .build()
                var last = 0L
                frames.setAnalyzer(worker) { image ->
                    val now = System.currentTimeMillis()
                    // About 12 pictures a second.
                    if (!closed.get() && now - last >= 80) {
                        last = now
                        vm.sendCameraFrame(jpegOf(image))
                    }
                    image.close()
                }
                val selector = if (front) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
                cameras.unbindAll()
                cameras.bindToLifecycle(owner, selector, view, frames)
            }
        }, main)
        onDispose {
            closed.set(true)
            provider?.unbindAll()
            worker.shutdown()
            vm.onCameraDenied(null)
        }
    }
}

private fun jpegOf(image: ImageProxy): String {
    val source = image.toBitmap()
    val turn = Matrix().apply { postRotate(image.imageInfo.rotationDegrees.toFloat()) }
    val upright = Bitmap.createBitmap(source, 0, 0, source.width, source.height, turn, true)
    val bytes = ByteArrayOutputStream()
    upright.compress(Bitmap.CompressFormat.JPEG, 60, bytes)
    return Base64.encodeToString(bytes.toByteArray(), Base64.NO_WRAP)
}

/** The phone as the PC's microphone, while this screen is open. */
@Composable
fun PhoneMic(vm: ControllerViewModel) {
    val context = LocalContext.current
    val granted = allowed(Manifest.permission.RECORD_AUDIO)
    var muted by remember { mutableStateOf(false) }
    Column(modifier = PAGE, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (!granted) {
            Text("Allow the microphone to use this")
        } else {
            Text(if (muted) "Muted" else "🎤 Speaking to the PC")
            Button(onClick = { muted = !muted }) { Text(if (muted) "Unmute" else "Mute") }
            Text("For Zoom or Meet, install VB-CABLE on the PC and pick \"CABLE Output\" as the microphone.")
        }
    }
    if (granted && !muted) {
        LaunchedEffect(Unit) { record(context, vm) }
    }
}

@SuppressLint("MissingPermission") // Only started after the permission was granted.
private suspend fun record(context: Context, vm: ControllerViewModel) = withContext(Dispatchers.IO) {
    val rate = 16_000
    val minimum = AudioRecord.getMinBufferSize(rate, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
    val recorder = AudioRecord(
        MediaRecorder.AudioSource.VOICE_COMMUNICATION,
        rate,
        AudioFormat.CHANNEL_IN_MONO,
        AudioFormat.ENCODING_PCM_16BIT,
        maxOf(minimum, 4096),
    )
    try {
        recorder.startRecording()
        val chunk = ByteArray(1280) // 40 ms
        while (isActive) {
            val read = recorder.read(chunk, 0, chunk.size)
            if (read <= 0) break
            vm.sendMic(Base64.encodeToString(chunk, 0, read, Base64.NO_WRAP))
        }
    } finally {
        recorder.release()
        vm.sendMic("")
    }
}
