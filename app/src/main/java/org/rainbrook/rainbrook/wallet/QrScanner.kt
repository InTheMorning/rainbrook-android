package org.rainbrook.rainbrook.wallet

import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BinaryBitmap
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.ReaderException
import com.google.zxing.common.HybridBinarizer
import com.google.zxing.qrcode.QRCodeReader
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.launch
import org.rainbrook.rainbrook.R
import org.rainbrook.rainbrook.ui.loadingLabel
import org.rainbrook.rainbrook.ui.politeLiveRegion

internal fun decodeQrLuminance(
    bytes: ByteArray,
    width: Int,
    height: Int,
    rowStride: Int = width,
    pixelStride: Int = 1,
): String? {
    val luminance = ByteArray(width * height) { index ->
        bytes[(index / width) * rowStride + (index % width) * pixelStride]
    }
    val source = PlanarYUVLuminanceSource(luminance, width, height, 0, 0, width, height, false)
    return try {
        QRCodeReader().decode(BinaryBitmap(HybridBinarizer(source))).text
    } catch (_: ReaderException) {
        null
    }
}

@Composable
fun QrScanner(
    error: String?,
    onText: suspend (String) -> Boolean,
    onCancel: () -> Unit,
    onCameraFailure: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val currentOnText by rememberUpdatedState(onText)
    val currentOnFailure by rememberUpdatedState(onCameraFailure)
    val previewView = remember(context) { PreviewView(context) }
    var cameraReady by remember(lifecycleOwner, previewView) { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    Dialog(onDismissRequest = onCancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        QrScannerContent(error, !cameraReady || checking, onCancel) {
            AndroidView(factory = { previewView }, modifier = Modifier.fillMaxSize())
        }
    }
    DisposableEffect(lifecycleOwner, previewView) {
        val executor = Executors.newSingleThreadExecutor()
        val active = AtomicBoolean(true)
        val pending = AtomicBoolean(false)
        val accepted = AtomicBoolean(false)
        val providerFuture = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
        val analysis = ImageAnalysis.Builder()
            .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
        analysis.setAnalyzer(executor) { image ->
            try {
                if (active.get() && !accepted.get() && !pending.get()) {
                    val plane = image.planes[0]
                    val buffer = plane.buffer.duplicate()
                    val bytes = ByteArray(buffer.remaining())
                    buffer.get(bytes)
                    val text = decodeQrLuminance(bytes, image.width, image.height, plane.rowStride, plane.pixelStride)
                    if (text != null && pending.compareAndSet(false, true)) {
                        scope.launch {
                            try {
                                if (active.get()) {
                                    checking = true
                                    accepted.set(currentOnText(text))
                                }
                            } finally {
                                checking = false
                                pending.set(false)
                            }
                        }
                    }
                }
            } finally {
                image.close()
            }
        }
        providerFuture.addListener({
            if (active.get()) {
                try {
                    val cameraProvider = providerFuture.get()
                    provider = cameraProvider
                    val selector = if (cameraProvider.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) {
                        CameraSelector.DEFAULT_BACK_CAMERA
                    } else {
                        CameraSelector.DEFAULT_FRONT_CAMERA
                    }
                    cameraProvider.bindToLifecycle(lifecycleOwner, selector, preview, analysis)
                    cameraReady = true
                } catch (_: Exception) {
                    currentOnFailure()
                }
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            active.set(false)
            analysis.clearAnalyzer()
            provider?.unbind(preview, analysis)
            executor.shutdown()
        }
    }
}

@Composable
internal fun QrScannerContent(
    error: String?,
    loading: Boolean,
    onCancel: () -> Unit,
    preview: @Composable () -> Unit = {},
) {
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            TextButton(onClick = onCancel) { Text(stringResource(android.R.string.cancel)) }
            Text(error ?: stringResource(R.string.wallet_scan_help), Modifier.padding(16.dp).politeLiveRegion(),
                color = if (error == null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.error)
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                preview()
                if (loading) CircularProgressIndicator(Modifier.loadingLabel())
            }
        }
    }
}
