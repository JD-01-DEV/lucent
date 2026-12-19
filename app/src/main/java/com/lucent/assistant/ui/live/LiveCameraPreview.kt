package com.lucent.assistant.ui.live

import android.content.Context
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.FlipCameraAndroid
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.VideocamOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.common.util.concurrent.ListenableFuture
import com.lucent.assistant.core.media.EncodedImage
import com.lucent.assistant.core.media.ImageEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import kotlin.coroutines.resume

/**
 * On-demand CameraX viewfinder for the Live sheet. Preview frames are only
 * rendered on screen. A single frame is captured into memory when the person
 * taps "Ask what camera sees"; it is discarded after the one-time vision
 * request (or immediately, if cloud vision is off/declined). Nothing is
 * recorded, saved or uploaded in the background.
 */
@Composable
internal fun LiveCameraPreview(
    lensFacing: Int,
    onFlip: () -> Unit,
    onClose: () -> Unit,
    onAskCamera: (EncodedImage) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val providerFuture = remember(context) { ProcessCameraProvider.getInstance(context) }
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }
    val imageCapture = remember {
        ImageCapture.Builder()
            .setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY)
            .build()
    }
    var failure by remember { mutableStateOf<String?>(null) }
    var capturing by remember { mutableStateOf(false) }
    var captureNote by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(lensFacing, lifecycleOwner, providerFuture) {
        failure = null
        captureNote = null
        val provider = providerFuture.awaitProvider(context) ?: run {
            failure = "Camera is unavailable on this device."
            return@LaunchedEffect
        }
        val selector = CameraSelector.Builder()
            .requireLensFacing(lensFacing)
            .build()
        if (!provider.hasCamera(selector)) {
            failure = if (lensFacing == CameraSelector.LENS_FACING_FRONT) {
                "Front camera is unavailable."
            } else {
                "Back camera is unavailable."
            }
            return@LaunchedEffect
        }
        runCatching {
            provider.unbindAll()
            val preview = Preview.Builder().build().also {
                it.setSurfaceProvider(previewView.surfaceProvider)
            }
            provider.bindToLifecycle(lifecycleOwner, selector, preview, imageCapture)
        }.onFailure {
            failure = "Camera preview could not start."
        }
    }

    DisposableEffect(providerFuture) {
        onDispose {
            runCatching {
                if (providerFuture.isDone) providerFuture.get().unbindAll()
            }
        }
    }

    fun captureFrame() {
        if (capturing || failure != null) return
        capturing = true
        captureNote = null
        runCatching {
            imageCapture.takePicture(
                ContextCompat.getMainExecutor(context),
                object : ImageCapture.OnImageCapturedCallback() {
                    override fun onCaptureSuccess(image: androidx.camera.core.ImageProxy) {
                        scope.launch {
                            val encoded = withContext(Dispatchers.Default) {
                                try {
                                    val bitmap = image.toBitmap()
                                    try {
                                        ImageEncoder.encodeJpeg(bitmap)
                                    } finally {
                                        bitmap.recycle()
                                    }
                                } catch (_: Throwable) {
                                    null
                                } finally {
                                    image.close()
                                }
                            }
                            capturing = false
                            if (encoded != null) {
                                captureNote = "Frame held in memory only"
                                onAskCamera(encoded)
                            } else {
                                captureNote = "The camera frame could not be prepared. Nothing was sent."
                            }
                        }
                    }

                    override fun onError(exception: ImageCaptureException) {
                        capturing = false
                        captureNote = "The camera frame could not be captured. Nothing was sent."
                    }
                }
            )
        }.onFailure {
            capturing = false
            captureNote = "The camera frame could not be captured. Nothing was sent."
        }
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(22.dp))
            .background(Color(0xFF07070A))
            .border(1.dp, LivePalette.Border, RoundedCornerShape(22.dp))
    ) {
        AndroidView(
            factory = { previewView },
            modifier = Modifier.fillMaxSize()
        )

        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            Color.Black.copy(alpha = 0.55f),
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.62f)
                        )
                    )
                )
        )

        if (failure != null) {
            Row(
                Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    Icons.Outlined.VideocamOff,
                    contentDescription = null,
                    tint = LivePalette.Muted,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    failure.orEmpty(),
                    color = LivePalette.Text,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Row(
            Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
                .clip(RoundedCornerShape(50))
                .background(Color.Black.copy(alpha = 0.52f))
                .padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(LivePalette.Red)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                "Camera preview · frame only on ask",
                color = LivePalette.Text.copy(alpha = 0.92f),
                style = MaterialTheme.typography.labelSmall
            )
        }

        IconButton(
            onClick = onClose,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(6.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.48f))
        ) {
            Icon(
                Icons.Outlined.Close,
                contentDescription = "Turn off camera",
                tint = LivePalette.Text
            )
        }

        IconButton(
            onClick = onFlip,
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.52f))
        ) {
            Icon(
                Icons.Outlined.FlipCameraAndroid,
                contentDescription = "Switch camera",
                tint = LivePalette.Text
            )
        }

        Button(
            onClick = ::captureFrame,
            enabled = !capturing && failure == null,
            colors = ButtonDefaults.buttonColors(
                containerColor = Color.Black.copy(alpha = 0.62f),
                contentColor = LivePalette.Text,
                disabledContainerColor = Color.Black.copy(alpha = 0.40f),
                disabledContentColor = LivePalette.Muted
            ),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
        ) {
            Icon(
                Icons.Outlined.PhotoCamera,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(7.dp))
            Text(
                when {
                    capturing -> "Capturing…"
                    else -> "Ask what camera sees"
                },
                style = MaterialTheme.typography.labelMedium
            )
        }

        captureNote?.let { note ->
            Text(
                note,
                color = LivePalette.Text.copy(alpha = 0.86f),
                style = MaterialTheme.typography.labelSmall,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(start = 14.dp, bottom = 58.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.Black.copy(alpha = 0.52f))
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            )
        }
    }
}

private suspend fun ListenableFuture<ProcessCameraProvider>.awaitProvider(
    context: Context
): ProcessCameraProvider? = suspendCancellableCoroutine { continuation ->
    val future = this
    future.addListener(
        {
            val provider = runCatching { future.get() }.getOrNull()
            if (continuation.isActive) continuation.resume(provider)
        },
        ContextCompat.getMainExecutor(context)
    )
}
