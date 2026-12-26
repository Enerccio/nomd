package io.github.enerccio.nomd.app.ui

import android.Manifest
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.exifinterface.media.ExifInterface
import io.github.enerccio.nomd.app.R
import io.github.enerccio.nomd.app.core.PhotoSource
import io.github.enerccio.nomd.protocol.Bytes
import io.github.enerccio.nomd.protocol.DocumentInput
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object Photos {
    /** A photo to send: turned upright, scaled to [maxSide] at most, JPEG. The server scales again; this keeps the upload small. */
    fun prepared(data: ByteArray, maxSide: Int = 1600, shorter: Int = maxSide): Bytes? {
        val bitmap = decode(data, shorter) ?: return null
        val side = max(bitmap.width, bitmap.height)
        val orientation = runCatching {
            ExifInterface(data.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
        val matrix = Matrix()
        if (side > maxSide) matrix.postScale(maxSide.toFloat() / side, maxSide.toFloat() / side)
        when (orientation) {
            ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
            ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
            ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> matrix.apply { postRotate(90f); postScale(-1f, 1f) }
            ExifInterface.ORIENTATION_TRANSVERSE -> matrix.apply { postRotate(270f); postScale(-1f, 1f) }
        }
        val upright = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        return Bytes(ByteArrayOutputStream().also { upright.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray())
    }

    /** The photo of a receipt or of a part of it: a long one keeps its width, so that its text can be read. */
    fun receipt(data: ByteArray): Bytes? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        if (bounds.outWidth <= 0) return null
        val scale = (RECEIPT_WIDTH.toDouble() / minOf(bounds.outWidth, bounds.outHeight)).coerceAtMost(1.0)
        return prepared(data, (max(bounds.outWidth, bounds.outHeight) * scale).roundToInt().coerceIn(1, 17_000), RECEIPT_WIDTH)
    }

    private const val RECEIPT_WIDTH = 1176

    /** The picture, read at a fraction of its size when it is much larger than [side] pixels. */
    fun decode(data: ByteArray, side: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(data, 0, data.size, bounds)
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (minOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= side) sample *= 2
        return BitmapFactory.decodeByteArray(data, 0, data.size, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}

/** PDFs picked to send. */
object Documents {
    /** The most a PDF may weigh. */
    const val MAX_BYTES = 20 * 1024 * 1024

    fun read(context: Context, uri: Uri): DocumentInput? {
        val data = bytes(context, uri, MAX_BYTES) ?: return null
        if (data.size < 4 || data.copyOf(4).decodeToString() != "%PDF") return null
        val name = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
        }.getOrNull()
        return DocumentInput(name = name ?: "document.pdf", data = Bytes(data))
    }

    fun bytes(context: Context, uri: Uri, limit: Int = Int.MAX_VALUE): ByteArray? = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }?.takeIf { it.size <= limit }
    }.getOrNull()
}

/** A picture decoded once and off the main thread. */
@Composable
private fun picture(data: ByteArray?, side: Dp): ImageBitmap? {
    val pixels = with(LocalDensity.current) { side.toPx().roundToInt() }
    return produceState<ImageBitmap?>(null, data, pixels) {
        value = data?.let { withContext(Dispatchers.Default) { Photos.decode(it, pixels)?.asImageBitmap() } }
    }.value
}

/** The bytes of a photo of the server; null until they are here (or when there is none). */
@Composable
fun serverPhoto(source: PhotoSource): ByteArray? {
    val model = LocalModel.current
    return produceState<ByteArray?>(null, source) { value = model.photo(source) }.value
}

/** A photo of the server's (a food's, a piece's), loaded when shown. */
@Composable
fun ServerPhoto(source: PhotoSource, size: Dp = 44.dp, modifier: Modifier = Modifier) {
    val image = picture(serverPhoto(source), size)
    val shape = RoundedCornerShape(size / 6)
    if (image != null) {
        Image(image, null, modifier.size(size).clip(shape), contentScale = ContentScale.Crop)
    } else {
        Box(modifier.size(size).clip(shape).background(MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            Icon(Icons.Outlined.Image, null, tint = secondary)
        }
    }
}

/** A small photo from the server; a tap shows it large. */
@Composable
fun ZoomablePhoto(source: PhotoSource, size: Dp = 44.dp) {
    var large by remember { mutableStateOf(false) }
    ServerPhoto(source, size, Modifier.clip(RoundedCornerShape(size / 6)).clickable(onClickLabel = stringResource(R.string.photo)) { large = true })
    if (large) Sheet({ large = false }) { Screen(stringResource(R.string.photo)) { LargePhoto(serverPhoto(source)) } }
}

/** A photo as large as the screen; two fingers enlarge and move it. */
@Composable
private fun LargePhoto(data: ByteArray?) {
    val image = picture(data, 1200.dp) ?: return Loading()
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Image(image, stringResource(R.string.photo), Modifier.fillMaxSize().padding(8.dp).pointerInput(Unit) {
        detectTransformGestures { _, pan, zoom, _ ->
            scale = (scale * zoom).coerceIn(1f, 6f)
            offset = if (scale == 1f) Offset.Zero else offset + pan
        }
    }.graphicsLayer {
        scaleX = scale
        scaleY = scale
        translationX = offset.x
        translationY = offset.y
    })
}

/** A photo over the width of the form. */
@Composable
fun WidePhoto(source: PhotoSource) {
    val image = picture(serverPhoto(source), 420.dp)
    if (image == null) Loading() else Image(image, stringResource(R.string.photo), Modifier.fillMaxWidth().heightIn(max = 420.dp).padding(12.dp).clip(RoundedCornerShape(8.dp)))
}

@Composable
private fun RemoveBadge(modifier: Modifier, onClick: () -> Unit) {
    Box(modifier.padding(3.dp).size(24.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.6f)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(Icons.Filled.Close, stringResource(R.string.remove), Modifier.size(16.dp), tint = Color.White)
    }
}

@Composable
fun PhotoThumbnail(data: Bytes, side: Dp) {
    val image = picture(data.data, side)
    Box(Modifier.size(side).clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        if (image != null) Image(image, stringResource(R.string.photo), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** Photos of the server and photos to send, small, each with a button that takes it out. */
@Composable
fun PhotoStrip(photos: List<Bytes>, kept: List<PhotoSource> = emptyList(), onRemoveKept: ((PhotoSource) -> Unit)? = null, onRemove: (Int) -> Unit) {
    if (photos.isEmpty() && kept.isEmpty()) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(8.dp)) {
        kept.forEach { source ->
            Box {
                ZoomablePhoto(source, 80.dp)
                if (onRemoveKept != null) RemoveBadge(Modifier.align(Alignment.TopEnd)) { onRemoveKept(source) }
            }
        }
        photos.forEachIndexed { index, photo ->
            Box {
                PhotoThumbnail(photo, 80.dp)
                RemoveBadge(Modifier.align(Alignment.TopEnd)) { onRemove(index) }
            }
        }
    }
}

@Composable
fun DocumentChip(name: String?, onRemove: (() -> Unit)? = null) {
    Row(
        Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 10.dp, vertical = 6.dp),
        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
    ) {
        Icon(Icons.Outlined.Description, null, Modifier.size(18.dp), tint = secondary)
        Text(name ?: "PDF", Modifier.widthIn(max = 200.dp), maxLines = 1, overflow = TextOverflow.MiddleEllipsis, style = MaterialTheme.typography.bodySmall)
        if (onRemove != null) Icon(Icons.Filled.Close, stringResource(R.string.remove), Modifier.size(18.dp).clickable(onClick = onRemove))
    }
}

/** PDFs to send, each with its name and a button that removes it. */
@Composable
fun DocumentStrip(documents: List<DocumentInput>, onRemove: (Int) -> Unit) {
    if (documents.isEmpty()) return
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 6.dp), Arrangement.spacedBy(8.dp)) {
        documents.forEachIndexed { index, document -> DocumentChip(document.name) { onRemove(index) } }
    }
}

/**
 * What adds photos: the camera (where the device has one), the library or the clipboard, as the items of a menu. Gives the photos ready to
 * send (JPEG, scaled); with [addDocuments] a copied PDF too.
 */
@Composable
fun photoMenu(multiple: Boolean = true, addDocuments: ((List<DocumentInput>) -> Unit)? = null, prepare: (ByteArray) -> Bytes? = { Photos.prepared(it) }, add: (List<Bytes>) -> Unit): () -> List<MenuItem> {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val give by rememberUpdatedState(add)
    val giveDocuments by rememberUpdatedState(addDocuments)
    var file by rememberSaveable { mutableStateOf<String?>(null) }

    fun send(uris: List<Uri>) {
        scope.launch {
            val photos = withContext(Dispatchers.IO) { uris.mapNotNull { uri -> Documents.bytes(context, uri)?.let(prepare) } }
            if (photos.isNotEmpty()) give(if (multiple) photos else photos.take(1))
        }
    }

    val shoot = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { taken ->
        val path = file ?: return@rememberLauncherForActivityResult
        file = null
        scope.launch {
            val photo = withContext(Dispatchers.IO) { File(path).let { f -> (if (taken) prepare(f.readBytes()) else null).also { f.delete() } } }
            if (photo != null) give(listOf(photo))
        }
    }

    fun camera() {
        val photo = File(File(context.cacheDir, "photos").apply { mkdirs() }, "photo-${System.currentTimeMillis()}.jpg")
        file = photo.path
        runCatching { shoot.launch(FileProvider.getUriForFile(context, context.packageName + ".files", photo)) }
    }

    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) camera() }
    val one = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) send(listOf(uri)) }
    val more = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(6)) { send(it) }
    val take = stringResource(R.string.take_a_photo)
    val choose = if (multiple) stringResource(R.string.choose_photos) else stringResource(R.string.choose_a_photo)
    val paste = stringResource(R.string.paste)
    return {
        buildList {
            if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY)) {
                add(MenuItem(take, Icons.Outlined.PhotoCamera) { if (mayUseCamera(context)) camera() else ask.launch(Manifest.permission.CAMERA) })
            }
            add(MenuItem(choose, Icons.Outlined.PhotoLibrary) {
                val images = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                if (multiple) more.launch(images) else one.launch(images)
            })
            val board = context.getSystemService(ClipboardManager::class.java)
            val kinds = board.primaryClipDescription
            val images = kinds?.hasMimeType("image/*") == true
            val documents = giveDocuments != null && kinds?.hasMimeType("application/pdf") == true
            if (images || documents) add(MenuItem(paste, Icons.Outlined.ContentPaste) {
                val clip = board.primaryClip ?: return@MenuItem
                val uris = (0 until clip.itemCount).mapNotNull { clip.getItemAt(it).uri }
                if (images) send(uris) else scope.launch {
                    withContext(Dispatchers.IO) { uris.mapNotNull { Documents.read(context, it) } }.takeIf { it.isNotEmpty() }?.let { giveDocuments?.invoke(it) }
                }
            })
        }
    }
}

fun mayUseCamera(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/** A row that adds photos. */
@Composable
fun PhotoRow(title: String, multiple: Boolean = true, addDocuments: ((List<DocumentInput>) -> Unit)? = null, prepare: (ByteArray) -> Bytes? = { Photos.prepared(it) }, add: (List<Bytes>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val items = photoMenu(multiple, addDocuments, prepare, add)
    Box {
        ActionRow(title, Icons.Outlined.PhotoCamera) { open = true }
        Menu(open, { open = false }, items)
    }
}

/** Picks PDFs (a restaurant's nutrition table), ready to send: what starts it. */
@Composable
fun documentPicker(add: (List<DocumentInput>) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val give by rememberUpdatedState(add)
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        scope.launch {
            val documents = withContext(Dispatchers.IO) { uris.mapNotNull { Documents.read(context, it) } }
            if (documents.isNotEmpty()) give(documents)
        }
    }
    return { runCatching { pick.launch(arrayOf("application/pdf")) } }
}
