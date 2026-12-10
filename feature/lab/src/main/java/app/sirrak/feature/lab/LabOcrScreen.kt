package app.sirrak.feature.lab

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.sirrak.core.design.PageScaffold
import app.sirrak.core.lab.LabImage
import app.sirrak.core.lab.LabOcrFailure
import app.sirrak.core.lab.LabOcrService
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The OCR task page (docs/69 §3.3): one image from the gallery or the camera, one extraction on the
 * device, then an editable result with copy and share. There is no progress percentage because the
 * engine reports none; the state is indeterminate and cancellable by leaving the page.
 */
@Composable
fun LabOcrScreen(
    engine: LabOcrService,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    // Device-test seam: the picker is a system activity, so a UI test hands the page a bundled page
    // directly and still runs the real engine through the same extraction button.
    initialImage: LabImage? = null,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val runner = remember(engine) { LabOcrRunner(engine) }
    val state by runner.state.collectAsStateWithLifecycle()
    val shareTitle = stringResource(R.string.lab_ocr_share_title)

    var image by remember { mutableStateOf(initialImage) }
    var preview by remember { mutableStateOf<Bitmap?>(null) }
    var editorText by remember { mutableStateOf("") }
    var notice by remember { mutableStateOf<Int?>(null) }
    var copied by remember { mutableStateOf(false) }
    var pendingCapture by remember { mutableStateOf<File?>(null) }
    var accepting by remember { mutableStateOf(false) }

    fun acceptBytes(bytes: ByteArray?, mimeType: String?) {
        if (bytes == null || bytes.isEmpty()) {
            notice = R.string.lab_ocr_pick_failed
            return
        }
        image = LabImage(bytes, mimeType)
        editorText = ""
        notice = null
        runner.reset()
    }

    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        accepting = true
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { context.contentResolver.openInputStream(uri)?.use { it.readBytes() } }.getOrNull()
            }
            acceptBytes(bytes, context.contentResolver.getType(uri))
            accepting = false
        }
    }

    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val file = pendingCapture
        pendingCapture = null
        if (!saved || file == null) return@rememberLauncherForActivityResult
        accepting = true
        scope.launch {
            val bytes = withContext(Dispatchers.IO) {
                runCatching { file.readBytes() }.getOrNull().also { file.delete() }
            }
            acceptBytes(bytes, "image/jpeg")
            accepting = false
        }
    }

    fun capture() {
        val directory = File(context.cacheDir, CAPTURE_DIRECTORY).apply { mkdirs() }
        val file = File(directory, "page-" + System.currentTimeMillis() + ".jpg")
        pendingCapture = file
        try {
            val uri = FileProvider.getUriForFile(context, context.packageName + FILE_PROVIDER_SUFFIX, file)
            camera.launch(uri)
        } catch (missing: ActivityNotFoundException) {
            pendingCapture = null
            notice = R.string.lab_ocr_camera_missing
        } catch (unexpected: Throwable) {
            pendingCapture = null
            notice = R.string.lab_ocr_pick_failed
        }
    }

    // Preview decode happens off the main thread and is sampled; the image itself is never stored.
    LaunchedEffect(image) {
        preview?.recycle()
        preview = null
        val bytes = image?.bytes ?: return@LaunchedEffect
        preview = withContext(Dispatchers.IO) { decodePreview(bytes) }
    }
    val currentPreview = rememberUpdatedState(preview)
    DisposableEffect(Unit) {
        onDispose { currentPreview.value?.recycle() }
    }

    LaunchedEffect(state) {
        val done = state as? LabOcrUiState.Done ?: return@LaunchedEffect
        editorText = done.result.text
    }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1_800)
            copied = false
        }
    }

    fun startExtraction() {
        val current = image ?: return
        notice = null
        scope.launch { runner.extract(current) }
    }

    PageScaffold(
        title = stringResource(R.string.lab_ocr_title),
        onBack = onBack,
        backContentDescription = stringResource(R.string.lab_back),
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (image == null) {
                Text(
                    text = stringResource(R.string.lab_ocr_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(onClick = { gallery.launch("image/*") }, enabled = !accepting) {
                        Text(stringResource(R.string.lab_ocr_pick_gallery))
                    }
                    OutlinedButton(onClick = ::capture, enabled = !accepting) {
                        Text(stringResource(R.string.lab_ocr_pick_camera))
                    }
                }
            } else {
                Preview(preview = preview)
                when (val currentState = state) {
                    LabOcrUiState.Working -> {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.size(12.dp))
                            Text(
                                text = stringResource(R.string.lab_ocr_extracting),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                        Text(
                            text = stringResource(R.string.lab_ocr_working_note),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    is LabOcrUiState.Done -> {
                        val result = currentState
                        if (result.result.text.isEmpty()) {
                            Text(
                                text = stringResource(R.string.lab_ocr_empty_result),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        } else {
                            ResultEditor(value = editorText, onValueChange = { editorText = it })
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = {
                                    clipboard.setText(AnnotatedString(editorText))
                                    copied = true
                                }) { Text(stringResource(R.string.lab_ocr_copy)) }
                                OutlinedButton(onClick = {
                                    shareText(context, shareTitle, editorText)
                                }) { Text(stringResource(R.string.lab_ocr_share)) }
                            }
                            if (copied) {
                                Text(
                                    text = stringResource(R.string.lab_ocr_copied),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                    LabOcrUiState.Idle -> {
                        Button(onClick = ::startExtraction) {
                            Text(stringResource(R.string.lab_ocr_extract))
                        }
                    }
                    is LabOcrUiState.Failed -> {
                        Text(
                            text = stringResource(failureMessage(currentState.failure)),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                        Button(onClick = ::startExtraction) {
                            Text(stringResource(R.string.lab_ocr_retry))
                        }
                    }
                }
                OutlinedButton(onClick = {
                    // Back to the two source buttons; the failure text and the run state are cleared.
                    image = null
                    editorText = ""
                    notice = null
                    runner.reset()
                }) { Text(stringResource(R.string.lab_ocr_another)) }
            }
            notice?.let { message ->
                Text(
                    text = stringResource(message),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
private fun Preview(preview: Bitmap?) {
    val bitmap = preview
    if (bitmap == null) return
    Image(
        bitmap = bitmap.asImageBitmap(),
        contentDescription = stringResource(R.string.lab_ocr_preview),
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxWidth()
            .height(220.dp)
            .clip(RoundedCornerShape(12.dp)),
    )
}

/**
 * The result is Arabic document text, so the field is right-to-left even in the English interface;
 * digits and Latin runs keep their own direction inside the line. The user may edit freely.
 */
@Composable
private fun ResultEditor(
    value: String,
    onValueChange: (String) -> Unit,
) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = stringResource(R.string.lab_ocr_result_label),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                modifier = Modifier.fillMaxWidth(),
                minLines = 6,
                textStyle = MaterialTheme.typography.bodyLarge,
                label = { Text(stringResource(R.string.lab_ocr_result_hint)) },
            )
        }
    }
}

private fun failureMessage(failure: LabOcrFailure): Int = when (failure) {
    LabOcrFailure.MODEL_MISSING -> R.string.lab_ocr_error_model
    LabOcrFailure.IMAGE_UNREADABLE -> R.string.lab_ocr_error_image
    LabOcrFailure.OUT_OF_MEMORY -> R.string.lab_ocr_error_memory
    LabOcrFailure.ENGINE_FAILED -> R.string.lab_ocr_error_engine
}

private fun decodePreview(bytes: ByteArray): Bitmap? = try {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    var sample = 1
    while (bounds.outWidth > 0 && maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= PREVIEW_MAX_SIDE) {
        sample *= 2
    }
    BitmapFactory.decodeByteArray(
        bytes,
        0,
        bytes.size,
        BitmapFactory.Options().apply {
            inSampleSize = sample
            inPreferredConfig = Bitmap.Config.ARGB_8888
        },
    )
} catch (ignored: Throwable) {
    null
}

private fun shareText(context: android.content.Context, title: String, text: String) {
    if (text.isBlank()) return
    val send = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, text)
    }
    context.startActivity(Intent.createChooser(send, title))
}

private const val PREVIEW_MAX_SIDE = 1600
private const val CAPTURE_DIRECTORY = "captures"
private const val FILE_PROVIDER_SUFFIX = ".fileprovider"
