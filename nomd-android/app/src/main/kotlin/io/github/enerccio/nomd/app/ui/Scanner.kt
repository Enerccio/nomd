package io.github.enerccio.nomd.app.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.protocol.Bytes
import java.io.ByteArrayOutputStream
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** Scans a barcode of a product or the QR code of the server with the camera; the code can be typed too (no camera, a worn label). */
@Composable
fun CodeScanner(qr: Boolean, onClose: () -> Unit, onFound: (String) -> Unit) {
    val context = LocalContext.current
    val hasCamera = remember { context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) }
    var allowed by remember { mutableStateOf(mayUseCamera(context)) }
    var refused by remember { mutableStateOf(false) }
    var typed by remember { mutableStateOf("") }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        allowed = it
        refused = !it
    }
    LaunchedEffect(Unit) { if (hasCamera && !allowed) ask.launch(Manifest.permission.CAMERA) }

    fun found(code: String) {
        onClose()
        onFound(code.trim())
    }
    Sheet(onClose) {
        Screen(if (qr) stringResource(R.string.scan_the_qr_code) else stringResource(R.string.scan_a_barcode)) {
            Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (hasCamera && allowed) {
                        val done = remember { AtomicBoolean(false) }
                        CameraPreview(CodeReader(qr), Modifier.fillMaxSize().clip(RoundedCornerShape(16.dp))) { code -> if (code != null && done.compareAndSet(false, true)) found(code) }
                    } else {
                        Text(
                            if (refused) stringResource(R.string.nomd_may_not_use_the_camera_allow_it_in_the)
                            else if (hasCamera) "" else stringResource(R.string.no_camera_scanner),
                            color = secondary, textAlign = TextAlign.Center,
                        )
                    }
                }
                Text(
                    when {
                        hasCamera && allowed -> if (qr) stringResource(R.string.point_the_camera_at_the_qr_code_of_the) else stringResource(R.string.point_the_camera_at_the_barcode)
                        else -> if (qr) stringResource(R.string.paste_the_pairing_link_instead) else stringResource(R.string.type_the_barcode_instead)
                    },
                    style = MaterialTheme.typography.bodySmall, color = secondary,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        typed, { typed = it }, Modifier.weight(1f), singleLine = true, shape = RoundedCornerShape(12.dp),
                        label = { Text(if (qr) "nomd://pair?…" else stringResource(R.string.barcode)) },
                        keyboardOptions = KeyboardOptions(keyboardType = if (qr) KeyboardType.Uri else KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions { if (typed.isNotBlank()) found(typed) },
                    )
                    Button({ found(typed) }, enabled = typed.isNotBlank()) { Text(stringResource(R.string.use)) }
                }
            }
        }
    }
}

/** Takes photos with the camera that scans, without leaving its view. */
class Shutter {
    internal val capture = ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build()

    /** Whether the camera can take photos while it scans (some old ones cannot). */
    var ready by mutableStateOf(false)
        internal set

    /** A photo, ready to send; null when it failed. */
    suspend fun photo(context: Context): Bytes? {
        val data = ByteArrayOutputStream()
        val taken = suspendCancellableCoroutine { waiting ->
            capture.takePicture(ImageCapture.OutputFileOptions.Builder(data).build(), ContextCompat.getMainExecutor(context), object : ImageCapture.OnImageSavedCallback {
                override fun onImageSaved(results: ImageCapture.OutputFileResults) = waiting.resume(true)
                override fun onError(error: ImageCaptureException) = waiting.resume(false)
            })
        }
        return if (taken) withContext(Dispatchers.Default) { Photos.prepared(data.toByteArray()) } else null
    }
}

/** The camera's picture; for every picture looked at [onCode] is given the code in it, or null. */
@Composable
internal fun CameraPreview(reader: CodeReader, modifier: Modifier, shutter: Shutter? = null, onCode: (String?) -> Unit) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val give by rememberUpdatedState(onCode)
    val view = remember {
        PreviewView(context).apply {
            scaleType = PreviewView.ScaleType.FILL_CENTER
            // a view of the texture: the surface of a dialog's window would show over its round corners
            implementationMode = PreviewView.ImplementationMode.COMPATIBLE
        }
    }
    val codes = remember { reader }
    DisposableEffect(owner) {
        val worker = Executors.newSingleThreadExecutor()
        val future = ProcessCameraProvider.getInstance(context)
        var provider: ProcessCameraProvider? = null
        var gone = false
        future.addListener({
            val cameras = runCatching { future.get() }.getOrNull() ?: return@addListener
            if (gone) return@addListener
            provider = cameras
            val preview = Preview.Builder().build().also { it.surfaceProvider = view.surfaceProvider }
            val analysis = ImageAnalysis.Builder().setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST).build()
            analysis.setAnalyzer(worker) { image ->
                val text = image.use { codes.read(it) }
                view.post { if (!gone) give(text?.ifEmpty { null }) }
            }
            runCatching {
                cameras.unbindAll()
                val camera = if (cameras.hasCamera(CameraSelector.DEFAULT_BACK_CAMERA)) CameraSelector.DEFAULT_BACK_CAMERA else CameraSelector.DEFAULT_FRONT_CAMERA
                if (shutter == null) cameras.bindToLifecycle(owner, camera, preview, analysis)
                else shutter.ready = runCatching { cameras.bindToLifecycle(owner, camera, preview, analysis, shutter.capture) }.isSuccess
                // a camera that cannot do all three at once only scans
                if (shutter?.ready == false) cameras.bindToLifecycle(owner, camera, preview, analysis)
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            gone = true
            shutter?.ready = false
            provider?.unbindAll()
            worker.shutdown()
        }
    }
    AndroidView({ view }, modifier)
}

/** zxing on the camera's luminance plane (Y of YUV_420_888): no colour conversion, no bitmap. A barcode is looked for in both directions. */
internal class CodeReader(private val qr: Boolean, productsOnly: Boolean = false) {
    private val reader = MultiFormatReader().apply {
        setHints(
            mapOf(
                DecodeHintType.POSSIBLE_FORMATS to if (qr) listOf(BarcodeFormat.QR_CODE) else if (productsOnly) PRODUCTS else listOf(
                    BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E, BarcodeFormat.CODE_128, BarcodeFormat.CODE_39, BarcodeFormat.ITF,
                ),
                DecodeHintType.TRY_HARDER to true,
            ),
        )
    }

    fun read(image: ImageProxy): String? {
        val plane = image.planes[0]
        val width = image.width
        val height = image.height
        val data = ByteArray(width * height)
        // the rows may be padded: copy the row's pixels only
        for (row in 0 until height) {
            plane.buffer.position(row * plane.rowStride)
            plane.buffer.get(data, row * width, width)
        }
        return read(data, width, height) ?: if (qr) null else read(turned(data, width, height), height, width)
    }

    fun read(data: ByteArray, width: Int, height: Int): String? = try {
        reader.decodeWithState(BinaryBitmap(HybridBinarizer(PlanarYUVLuminanceSource(data, width, height, 0, 0, width, height, false)))).text
    } catch (_: Exception) {
        null
    } finally {
        reader.reset()
    }

    private fun turned(data: ByteArray, width: Int, height: Int): ByteArray {
        val turned = ByteArray(data.size)
        for (y in 0 until height) for (x in 0 until width) turned[x * height + height - 1 - y] = data[y * width + x]
        return turned
    }

    private companion object {
        /** The codes of goods, each with a check digit: what the shopping scans one after another. */
        val PRODUCTS = listOf(BarcodeFormat.EAN_13, BarcodeFormat.EAN_8, BarcodeFormat.UPC_A, BarcodeFormat.UPC_E)
    }
}
