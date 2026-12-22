package uz.assistent.feature.chat

import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.SystemClock
import android.util.Base64
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import java.io.ByteArrayOutputStream
import java.util.UUID
import java.util.concurrent.Executors
import uz.assistent.domain.model.Attachment
import uz.assistent.domain.model.AttachmentKind

/**
 * Holds the latest downscaled JPEG camera frame in memory so spoken Gemini Live queries
 * attach instant visual context without shutter delay.
 */
class LiveFrameHolder {
    @Volatile
    var latestJpegBase64: String? = null

    fun snapshotAttachment(): Attachment? {
        val b64 = latestJpegBase64 ?: return null
        return Attachment(
            id = UUID.randomUUID().toString(),
            name = "live_camera.jpg",
            mimeType = "image/jpeg",
            kind = AttachmentKind.IMAGE,
            uri = "",
            base64Data = b64,
        )
    }

    fun clear() {
        latestJpegBase64 = null
    }
}

@Composable
fun LiveCameraPreview(
    useFrontCamera: Boolean,
    frameHolder: LiveFrameHolder,
    onCameraError: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember {
        PreviewView(context).apply {
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
            scaleType = PreviewView.ScaleType.FILL_CENTER
        }
    }

    DisposableEffect(previewView, useFrontCamera, lifecycleOwner) {
        val mainExecutor = ContextCompat.getMainExecutor(context)
        val analysisExecutor = Executors.newSingleThreadExecutor()
        val future = ProcessCameraProvider.getInstance(context)
        var providerRef: ProcessCameraProvider? = null
        var disposed = false

        future.addListener(
            {
                if (disposed) return@addListener
                runCatching {
                    val provider = future.get()
                    providerRef = provider

                    val preferred = if (useFrontCamera) {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    } else {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    }
                    val selector = when {
                        provider.hasCamera(preferred) -> preferred
                        provider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA) -> CameraSelector.DEFAULT_BACK_CAMERA
                        provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA) -> CameraSelector.DEFAULT_FRONT_CAMERA
                        else -> throw IllegalStateException("Kamera topilmadi")
                    }

                    val preview = Preview.Builder().build().also {
                        it.surfaceProvider = previewView.surfaceProvider
                    }

                    var lastEncodedAt = 0L
                    val analysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setOutputImageFormat(ImageAnalysis.OUTPUT_IMAGE_FORMAT_RGBA_8888)
                        .build()
                        .apply {
                            setAnalyzer(analysisExecutor) { image ->
                                try {
                                    val now = SystemClock.elapsedRealtime()
                                    if (now - lastEncodedAt >= 850L) {
                                        encodeFrame(image)?.let { b64 ->
                                            frameHolder.latestJpegBase64 = b64
                                            lastEncodedAt = now
                                        }
                                    }
                                } finally {
                                    image.close()
                                }
                            }
                        }

                    provider.unbindAll()
                    provider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                }.onFailure { err ->
                    onCameraError(err.message ?: "Kamera ulanmadi")
                }
            },
            mainExecutor,
        )

        onDispose {
            disposed = true
            runCatching { providerRef?.unbindAll() }
            frameHolder.clear()
            analysisExecutor.shutdown()
        }
    }

    AndroidView(
        factory = { previewView },
        modifier = modifier,
    )
}

private fun encodeFrame(image: ImageProxy): String? = runCatching {
    val raw = image.toBitmap()
    val rotation = image.imageInfo.rotationDegrees
    val rotated = if (rotation != 0) {
        val m = Matrix().apply { postRotate(rotation.toFloat()) }
        Bitmap.createBitmap(raw, 0, 0, raw.width, raw.height, m, true).also {
            if (it !== raw) raw.recycle()
        }
    } else {
        raw
    }
    val maxDim = 768
    val scaled = if (rotated.width > maxDim || rotated.height > maxDim) {
        val ratio = maxDim.toFloat() / maxOf(rotated.width, rotated.height).toFloat()
        Bitmap.createScaledBitmap(
            rotated,
            (rotated.width * ratio).toInt().coerceAtLeast(1),
            (rotated.height * ratio).toInt().coerceAtLeast(1),
            true,
        ).also {
            if (it !== rotated) rotated.recycle()
        }
    } else {
        rotated
    }
    val out = ByteArrayOutputStream()
    scaled.compress(Bitmap.CompressFormat.JPEG, 76, out)
    scaled.recycle()
    Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
}.getOrNull()
