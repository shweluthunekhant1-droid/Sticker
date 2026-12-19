package com.freepix.stickerstudio

import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Movie
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import android.widget.VideoView
import com.freepix.stickerstudio.core.StickerExportFormat
import com.freepix.stickerstudio.core.StickerExportRules
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Ink = Color(0xFF090909)
private val Panel = Color(0xFF171717)
private val Gold = Color(0xFFD6B36A)
private val Cream = Color(0xFFE8E1D2)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { StudioScreen() } }
    }
}

private data class EraserMark(val x: Float, val y: Float, val radius: Float)

private data class EditorSnapshot(
    val sourceUri: String?,
    val caption: String,
    val captionSize: Float,
    val captionColor: Int,
    val captionY: Float,
    val outline: Float,
    val stickerBorder: Float,
    val stickerBorderColor: Int,
    val square: Boolean,
    val cutout: Boolean,
    val brushRadius: Float,
    val eraseMarks: List<EraserMark>
)

private data class SavedSticker(
    val pack: String,
    val uri: String,
    val category: String = "General",
    val favorite: Boolean = false,
    val mimeType: String = "image/png",
    val animated: Boolean = false
)

@Composable
private fun StudioScreen() {
    val context = LocalContext.current
    var source by remember { mutableStateOf<Uri?>(null) }
    var caption by remember { mutableStateOf("") }
    var captionSize by remember { mutableFloatStateOf(42f) }
    var captionColor by remember { mutableIntStateOf(android.graphics.Color.WHITE) }
    var captionY by remember { mutableFloatStateOf(468f) }
    var captionSizeTracking by remember { mutableStateOf(false) }
    var captionYTracking by remember { mutableStateOf(false) }
    var outline by remember { mutableFloatStateOf(5f) }
    var stickerBorder by remember { mutableFloatStateOf(0f) }
    var stickerBorderColor by remember { mutableIntStateOf(android.graphics.Color.WHITE) }
    var square by remember { mutableStateOf(true) }
    var cutout by remember { mutableStateOf(false) }
    var eraseMode by remember { mutableStateOf(false) }
    var brushRadius by remember { mutableFloatStateOf(22f) }
    var eraseMarks by remember { mutableStateOf(emptyList<EraserMark>()) }
    val undoHistory = remember { mutableStateListOf<EditorSnapshot>() }
    val redoHistory = remember { mutableStateListOf<EditorSnapshot>() }
    var outlineTracking by remember { mutableStateOf(false) }
    var borderTracking by remember { mutableStateOf(false) }
    var brushTracking by remember { mutableStateOf(false) }
    fun currentEditorSnapshot() = EditorSnapshot(
        source?.toString(), caption, captionSize, captionColor, captionY, outline, stickerBorder, stickerBorderColor,
        square, cutout, brushRadius, eraseMarks.toList()
    )
    fun pushEditorUndo() {
        undoHistory.add(currentEditorSnapshot())
        if (undoHistory.size > 50) undoHistory.removeAt(0)
        redoHistory.clear()
    }
    fun restoreEditorSnapshot(snapshot: EditorSnapshot) {
        source = snapshot.sourceUri?.let(Uri::parse)
        caption = snapshot.caption
        captionSize = snapshot.captionSize
        captionColor = snapshot.captionColor
        captionY = snapshot.captionY
        outline = snapshot.outline
        stickerBorder = snapshot.stickerBorder
        stickerBorderColor = snapshot.stickerBorderColor
        square = snapshot.square
        cutout = snapshot.cutout
        brushRadius = snapshot.brushRadius
        eraseMarks = snapshot.eraseMarks
    }
    fun undoEditor() {
        if (undoHistory.isNotEmpty()) {
            redoHistory.add(currentEditorSnapshot())
            restoreEditorSnapshot(undoHistory.removeAt(undoHistory.lastIndex))
        }
    }
    fun redoEditor() {
        if (redoHistory.isNotEmpty()) {
            undoHistory.add(currentEditorSnapshot())
            restoreEditorSnapshot(redoHistory.removeAt(redoHistory.lastIndex))
        }
    }
    var packName by remember { mutableStateOf("My Stickers") }
    var category by remember { mutableStateOf("General") }
    var library by remember { mutableStateOf(readPack(context)) }
    var showLibrary by remember { mutableStateOf(false) }
    var showMotionStudio by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }
    var favoritesOnly by remember { mutableStateOf(false) }
    var selectedCategory by remember { mutableStateOf("All") }
    var renameFrom by remember { mutableStateOf("") }
    var renameTo by remember { mutableStateOf("") }
    var pendingExportPack by remember { mutableStateOf<String?>(null) }
    var animationUri by remember { mutableStateOf<Uri?>(null) }
    var animationIsGif by remember { mutableStateOf(true) }
    var animationDurationMs by remember { mutableIntStateOf(1000) }
    var trimStartMs by remember { mutableIntStateOf(0) }
    var trimEndMs by remember { mutableIntStateOf(1000) }
    var exportingAnimation by remember { mutableStateOf(false) }
    var lastAnimationUri by remember { mutableStateOf<Uri?>(null) }
    var lastAnimationMime by remember { mutableStateOf("image/gif") }
    val scope = rememberCoroutineScope()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) {
        if (it != null) {
            pushEditorUndo()
            source = it
            eraseMarks = emptyList()
        }
    }
    val animationPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { picked ->
        animationUri = picked
        lastAnimationUri = null
        if (picked != null) {
            animationIsGif = AnimationProcessor.isGif(context, picked)
            val duration = AnimationProcessor.durationMillis(context, picked) ?: 1000
            animationDurationMs = duration.coerceIn(200, 10_000)
            trimStartMs = 0
            trimEndMs = animationDurationMs
        }
    }
    val exportPackPicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/zip")) { target ->
        val name = pendingExportPack
        if (target != null && name != null) {
            val success = exportPackZip(context, name, library, target)
            Toast.makeText(context, if (success) "Pack ZIP Export ပြီးပါပြီ" else "Pack ZIP Export မအောင်မြင်ပါ", Toast.LENGTH_LONG).show()
        }
        pendingExportPack = null
    }
    val importPackPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { sourceUri ->
        if (sourceUri != null) {
            val imported = importPackZip(context, sourceUri, library)
            if (imported != null) {
                library = library + imported
                writePack(context, library)
                Toast.makeText(context, "Pack ${imported.size} ခု Import ပြီးပါပြီ", Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(context, "ZIP ဖိုင် သို့မဟုတ် Sticker အချက်အလက် မမှန်ပါ", Toast.LENGTH_LONG).show()
            }
        }
    }
    val preview by produceState<Bitmap?>(
        null, source, caption, captionSize, captionColor, captionY, outline, square,
        cutout, eraseMarks, stickerBorder, stickerBorderColor
    ) {
        val uri = source
        if (uri == null) {
            value = null
        } else {
            delay(75)
            value = withContext(Dispatchers.IO) {
                runCatching {
                    val raw = decodeSampledBitmap(context, uri) ?: error("Image unavailable")
                    try {
                        renderSticker(raw, caption, captionSize, captionColor, captionY, outline.toInt(), square, cutout, eraseMarks, stickerBorder.toInt(), stickerBorderColor)
                    } finally {
                        raw.recycle()
                    }
                }.getOrNull()
            }
        }
    }
    DisposableEffect(preview) {
        val ownedPreview = preview
        onDispose { ownedPreview?.let { if (!it.isRecycled) it.recycle() } }
    }

    Column(Modifier.fillMaxSize().background(Ink).padding(16.dp)) {
        Text("FREEPIX", color = Gold, fontSize = 28.sp, fontWeight = FontWeight.Black, letterSpacing = 5.sp)
        Text("STICKER STUDIO", color = Cream, fontSize = 11.sp, letterSpacing = 3.sp)
        Spacer(Modifier.height(10.dp))
        Box(
            Modifier.fillMaxWidth().height(112.dp).background(Panel, RoundedCornerShape(18.dp)).padding(14.dp)
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val cx = size.width * 0.82f
                val cy = size.height * 0.50f
                drawCircle(Gold.copy(alpha = 0.10f), radius = size.height * 0.49f, center = androidx.compose.ui.geometry.Offset(cx, cy))
                drawCircle(Gold.copy(alpha = 0.20f), radius = size.height * 0.34f, center = androidx.compose.ui.geometry.Offset(cx, cy))
                drawRoundRect(Cream.copy(alpha = 0.95f), topLeft = androidx.compose.ui.geometry.Offset(cx - 22.dp.toPx(), cy - 25.dp.toPx()), size = androidx.compose.ui.geometry.Size(44.dp.toPx(), 50.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(9.dp.toPx()))
                drawRoundRect(Gold, topLeft = androidx.compose.ui.geometry.Offset(cx - 14.dp.toPx(), cy - 17.dp.toPx()), size = androidx.compose.ui.geometry.Size(28.dp.toPx(), 34.dp.toPx()), cornerRadius = androidx.compose.ui.geometry.CornerRadius(6.dp.toPx()))
            }
            Column(Modifier.align(Alignment.CenterStart)) {
                Text("CREATE YOUR WORLD", color = Gold, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
                Text("Make it a sticker.", color = Cream, fontSize = 19.sp, fontWeight = FontWeight.Black)
                Text("DESIGN  •  ANIMATE  •  SHARE", color = Color.LightGray, fontSize = 8.sp, letterSpacing = 1.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = !showLibrary, onClick = { showLibrary = false; showMotionStudio = false }, label = { Text("EDITOR") })
            FilterChip(selected = showLibrary, onClick = { showLibrary = true; showMotionStudio = false }, label = { Text("MY PACK") })
            FilterChip(selected = showMotionStudio, onClick = { showMotionStudio = true; showLibrary = false }, label = { Text("MOTION") })
        }

        if (showMotionStudio) {
            MotionStudioScreen(preview) { savedUri, mimeType ->
                library = library + SavedSticker(
                    packName.trim().ifBlank { "My Stickers" },
                    savedUri.toString(),
                    category.trim().ifBlank { "General" },
                    mimeType = mimeType,
                    animated = true
                )
                writePack(context, library)
            }
        } else if (!showLibrary) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.fillMaxWidth().height(220.dp).background(Panel, RoundedCornerShape(18.dp)).padding(12.dp),
                    contentAlignment = Alignment.Center
                ) {
                    if (preview != null) {
                        val previewBitmap = preview!!
                        Image(previewBitmap.asImageBitmap(), "Sticker preview", Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
                        Canvas(
                            Modifier.fillMaxSize().pointerInput(eraseMode, brushRadius, source) {
                                if (eraseMode) {
                                    detectDragGestures(
                                        onDragStart = { position ->
                                            val side = minOf(size.width, size.height).toFloat()
                                            val left = (size.width - side) / 2f
                                            val top = (size.height - side) / 2f
                                            val x = ((position.x - left) / side * 512f).coerceIn(0f, 512f)
                                            val y = ((position.y - top) / side * 512f).coerceIn(0f, 512f)
                                            pushEditorUndo()
                                            eraseMarks = eraseMarks + EraserMark(x, y, brushRadius)
                                        },
                                        onDrag = { change, _ ->
                                            change.consume()
                                            val side = minOf(size.width, size.height).toFloat()
                                            val left = (size.width - side) / 2f
                                            val top = (size.height - side) / 2f
                                            val x = ((change.position.x - left) / side * 512f).coerceIn(0f, 512f)
                                            val y = ((change.position.y - top) / side * 512f).coerceIn(0f, 512f)
                                            eraseMarks = eraseMarks + EraserMark(x, y, brushRadius)
                                        }
                                    )
                                }
                            }
                        ) { }
                    } else {
                        Text("ပုံရွေးပြီး Sticker စတင်ဖန်တီးပါ", color = Gold)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { picker.launch("image/*") },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                    ) { Text("ပုံရွေးရန်") }
                    OutlinedButton(onClick = { pushEditorUndo(); square = !square }, modifier = Modifier.weight(1f)) {
                        Text(if (square) "Square crop: ON" else "Square crop: OFF", color = Gold)
                    }
                }
                OutlinedButton(
                    onClick = { pushEditorUndo(); cutout = !cutout },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (cutout) "နောက်ခံဖယ်ရှားမှု: ON" else "နောက်ခံဖယ်ရှားမှု: OFF (Flat background)", color = Gold)
                }
                EditorSection(title = "ANIMATION STUDIO • GIF / VIDEO / WEBP") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = { animationPicker.launch("image/gif") },
                        modifier = Modifier.weight(1f)
                    ) { Text("GIF Import", color = Gold) }
                    OutlinedButton(
                        onClick = { animationPicker.launch("video/*") },
                        modifier = Modifier.weight(1f)
                    ) { Text("Video Import", color = Gold) }
                }
                if (animationUri != null) {
                    Text(
                        "Animation: ${if (animationIsGif) "GIF" else "Video"} • ${animationDurationMs} ms",
                        color = Gold,
                        fontSize = 11.sp
                    )
                    if (animationIsGif) {
                        AnimatedGifPreview(animationUri!!, animationDurationMs)
                    } else {
                        AndroidView(
                            factory = { viewContext ->
                                VideoView(viewContext).apply {
                                    tag = animationUri
                                    setVideoURI(animationUri)
                                    setOnPreparedListener { player ->
                                        player.isLooping = true
                                        start()
                                    }
                                }
                            },
                            update = { view ->
                                if (view.tag != animationUri) {
                                    view.tag = animationUri
                                    view.setVideoURI(animationUri)
                                    view.setOnPreparedListener { player ->
                                        player.isLooping = true
                                        view.start()
                                    }
                                }
                            },
                            modifier = Modifier.fillMaxWidth().height(150.dp)
                        )
                    }
                    Text("Trim Start: ${trimStartMs} ms", color = Cream, fontSize = 10.sp)
                    Slider(
                        value = trimStartMs.toFloat(),
                        onValueChange = { trimStartMs = it.toInt().coerceIn(0, (trimEndMs - 100).coerceAtLeast(0)) },
                        valueRange = 0f..(animationDurationMs - 100).coerceAtLeast(0).toFloat()
                    )
                    Text("Trim End: ${trimEndMs} ms", color = Cream, fontSize = 10.sp)
                    Slider(
                        value = trimEndMs.toFloat(),
                        onValueChange = { trimEndMs = it.toInt().coerceIn(trimStartMs + 100, animationDurationMs) },
                        valueRange = (trimStartMs + 100).coerceAtMost(animationDurationMs).toFloat()..animationDurationMs.toFloat()
                    )
                    Button(
                        onClick = {
                            val uri = animationUri ?: return@Button
                            scope.launch {
                                exportingAnimation = true
                                val saved = withContext(Dispatchers.IO) {
                                    AnimationProcessor.exportGif(context, uri, trimStartMs, trimEndMs)
                                }
                                exportingAnimation = false
                                if (saved != null) {
                                    lastAnimationUri = saved
                                    lastAnimationMime = "image/gif"
                                    library = library + SavedSticker(
                                        packName.trim().ifBlank { "My Stickers" },
                                        saved.toString(),
                                        category.trim().ifBlank { "General" },
                                        mimeType = "image/gif",
                                        animated = true
                                    )
                                    writePack(context, library)
                                    Toast.makeText(context, "Animated GIF ကို Pictures/FREEPIX နှင့် Pack ထဲသိမ်းပြီးပါပြီ", Toast.LENGTH_LONG).show()
                                } else {
                                    Toast.makeText(context, "GIF Export မအောင်မြင်ပါ", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        enabled = !exportingAnimation && trimEndMs - trimStartMs >= 100,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                    ) { Text(if (exportingAnimation) "GIF Export လုပ်နေသည်..." else "Animated GIF Export") }
                    OutlinedButton(
                        onClick = {
                            val uri = animationUri ?: return@OutlinedButton
                            scope.launch {
                                exportingAnimation = true
                                val saved = withContext(Dispatchers.IO) {
                                    AnimationProcessor.exportAnimatedWebp(context, uri, trimStartMs, trimEndMs)
                                }
                                exportingAnimation = false
                                if (saved != null) {
                                    lastAnimationUri = saved
                                    lastAnimationMime = "image/webp"
                                    library = library + SavedSticker(
                                        packName.trim().ifBlank { "My Stickers" },
                                        saved.toString(),
                                        category.trim().ifBlank { "General" },
                                        mimeType = "image/webp",
                                        animated = true
                                    )
                                    writePack(context, library)
                                    Toast.makeText(context, "Animated WEBP ကို WhatsApp Pack ထဲသိမ်းပြီးပါပြီ", Toast.LENGTH_LONG).show()
                                } else {
                                    Toast.makeText(context, "Animated WEBP 500 KB အောက်မရောက်ပါ။ Trim ကိုတိုအောင်လုပ်ပါ", Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        enabled = !exportingAnimation && trimEndMs - trimStartMs >= 100,
                        modifier = Modifier.fillMaxWidth()
                    ) { Text("Animated WEBP Export (WhatsApp)", color = Gold) }
                    if (lastAnimationUri != null) {
                        OutlinedButton(
                            onClick = {
                                val send = Intent(Intent.ACTION_SEND).apply {
                                    type = lastAnimationMime
                                    putExtra(Intent.EXTRA_STREAM, lastAnimationUri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(send, "Share animated sticker"))
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) { Text("Animated File Share", color = Gold) }
                    }
                }
                }
                EditorSection(title = "MANUAL CUTOUT") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { eraseMode = !eraseMode }, modifier = Modifier.weight(1f)) {
                        Text(if (eraseMode) "Manual Eraser: ON" else "Manual Eraser: OFF", color = Gold)
                    }
                    OutlinedButton(
                        onClick = { pushEditorUndo(); eraseMarks = emptyList() },
                        enabled = eraseMarks.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) { Text("Eraser Clear", color = Gold) }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Brush", color = Cream)
                    Slider(
                        value = brushRadius,
                        onValueChange = { if (!brushTracking) { pushEditorUndo(); brushTracking = true }; brushRadius = it },
                        onValueChangeFinished = { brushTracking = false },
                        valueRange = 6f..60f,
                        modifier = Modifier.weight(1f)
                    )
                    Text(brushRadius.toInt().toString(), color = Gold)
                }
                }
                EditorSection(title = "TEXT & POSITION") {
                OutlinedTextField(
                    value = caption,
                    onValueChange = { if (it != caption) pushEditorUndo(); caption = it.take(40) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Sticker စာသား") },
                    singleLine = true
                )
                Text("စာလုံးအရွယ်: ${captionSize.toInt()}", color = Cream, fontSize = 11.sp)
                Slider(
                    value = captionSize,
                    onValueChange = {
                        if (!captionSizeTracking) { pushEditorUndo(); captionSizeTracking = true }
                        captionSize = it
                    },
                    onValueChangeFinished = { captionSizeTracking = false },
                    valueRange = 18f..72f
                )
                Text("စာသားအမြင့်: ${captionY.toInt()}", color = Cream, fontSize = 11.sp)
                Slider(
                    value = captionY,
                    onValueChange = {
                        if (!captionYTracking) { pushEditorUndo(); captionYTracking = true }
                        captionY = it
                    },
                    onValueChangeFinished = { captionYTracking = false },
                    valueRange = 80f..480f
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = captionColor == android.graphics.Color.WHITE, onClick = { pushEditorUndo(); captionColor = android.graphics.Color.WHITE }, label = { Text("White") })
                    FilterChip(selected = captionColor == android.graphics.Color.BLACK, onClick = { pushEditorUndo(); captionColor = android.graphics.Color.BLACK }, label = { Text("Black") })
                    FilterChip(selected = captionColor == 0xFFD6B36A.toInt(), onClick = { pushEditorUndo(); captionColor = 0xFFD6B36A.toInt() }, label = { Text("Gold") })
                    FilterChip(selected = captionColor == 0xFFFF6B6B.toInt(), onClick = { pushEditorUndo(); captionColor = 0xFFFF6B6B.toInt() }, label = { Text("Red") })
                }
                }
                OutlinedTextField(
                    value = packName,
                    onValueChange = { packName = it.take(32) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Pack အမည်") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = category,
                    onValueChange = { category = it.take(24) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Category") },
                    singleLine = true
                )
                EditorSection(title = "OUTLINE & DECORATION") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Outline", color = Cream)
                    Slider(
                        value = outline,
                        onValueChange = { if (!outlineTracking) { pushEditorUndo(); outlineTracking = true }; outline = it },
                        onValueChangeFinished = { outlineTracking = false },
                        valueRange = 0f..24f,
                        modifier = Modifier.weight(1f)
                    )
                    Text(outline.toInt().toString(), color = Gold)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Sticker Border", color = Cream, fontSize = 12.sp)
                    Slider(
                        value = stickerBorder,
                        onValueChange = { if (!borderTracking) { pushEditorUndo(); borderTracking = true }; stickerBorder = it },
                        onValueChangeFinished = { borderTracking = false },
                        valueRange = 0f..16f,
                        modifier = Modifier.weight(1f)
                    )
                    Text(stickerBorder.toInt().toString(), color = Gold)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(selected = stickerBorderColor == android.graphics.Color.WHITE, onClick = { pushEditorUndo(); stickerBorderColor = android.graphics.Color.WHITE }, label = { Text("White") })
                    FilterChip(selected = stickerBorderColor == 0xFFD6B36A.toInt(), onClick = { pushEditorUndo(); stickerBorderColor = 0xFFD6B36A.toInt() }, label = { Text("Gold") })
                    FilterChip(selected = stickerBorderColor == android.graphics.Color.BLACK, onClick = { pushEditorUndo(); stickerBorderColor = android.graphics.Color.BLACK }, label = { Text("Black") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("❤️", "⭐", "😂", "🔥", "✨").forEach { emoji ->
                        AssistChip(onClick = { pushEditorUndo(); caption = (caption + emoji).take(40) }, label = { Text(emoji) })
                    }
                }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedButton(
                        onClick = { undoEditor() },
                        enabled = undoHistory.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) { Text("Undo") }
                    OutlinedButton(
                        onClick = { redoEditor() },
                        enabled = redoHistory.isNotEmpty(),
                        modifier = Modifier.weight(1f)
                    ) { Text("Redo") }
                    Button(
                        onClick = {
                            preview?.let { image ->
                                exportPng(context, image)?.let { uri ->
                                    library = library + SavedSticker(
                                        packName.trim().ifBlank { "My Stickers" },
                                        uri.toString(),
                                        category.trim().ifBlank { "General" }
                                    )
                                    writePack(context, library)
                                    Toast.makeText(context, "Pictures/FREEPIX ထဲ သိမ်းပြီးပါပြီ", Toast.LENGTH_SHORT).show()
                                }
                            }
                        },
                        enabled = preview != null,
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
                    ) { Text("Save PNG") }
                }
                OutlinedButton(
                    onClick = {
                        preview?.let { image ->
                            val uri = exportWebp(context, image, 100L * 1024L)
                            if (uri != null) {
                                library = library + SavedSticker(
                                    packName.trim().ifBlank { "My Stickers" },
                                    uri.toString(),
                                    category.trim().ifBlank { "General" },
                                    mimeType = "image/webp"
                                )
                                writePack(context, library)
                                Toast.makeText(context, "WhatsApp အတွက် WEBP Sticker Pack ထဲ သိမ်းပြီးပါပြီ", Toast.LENGTH_SHORT).show()
                            } else {
                                Toast.makeText(context, "Transparent WEBP ကို 512 KB အောက်ဖြစ်အောင် ပြင်ပါ", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    enabled = preview != null,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("WEBP Sticker ကို Pack ထဲသိမ်းရန်", color = Gold) }
                OutlinedButton(
                    onClick = {
                        val uri = preview?.let { exportWebp(context, it) }
                        if (uri != null) {
                            Toast.makeText(context, "WEBP သိမ်းပြီးပါပြီ", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "နောက်ခံပွင့်လင်းမှုရှိပြီး 512 KB အောက်ဖြစ်ရန် လိုအပ်သည်", Toast.LENGTH_LONG).show()
                        }
                    },
                    enabled = preview != null,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Static WEBP Export (512 × 512)", color = Gold) }
                OutlinedButton(
                    onClick = {
                        val uri = preview?.let { exportPng(context, it) }
                        if (uri != null) {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "image/png"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(send, "Share sticker"))
                        }
                    },
                    enabled = preview != null,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("PNG ကို App များသို့ Share", color = Gold) }
                OutlinedButton(
                    onClick = {
                        val uri = preview?.let { exportWebp(context, it) }
                        if (uri != null) {
                            val send = Intent(Intent.ACTION_SEND).apply {
                                type = "image/webp"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }
                            context.startActivity(Intent.createChooser(send, "Share static WEBP sticker"))
                        } else {
                            Toast.makeText(context, "WEBP Sticker ကို Export မလုပ်နိုင်ပါ", Toast.LENGTH_LONG).show()
                        }
                    },
                    enabled = preview != null,
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Static WEBP ကို Telegram / အခြား App သို့ Share", color = Gold) }
            }
        } else {
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Pack / Category ရှာရန်") },
                singleLine = true
            )
            OutlinedButton(
                onClick = { importPackPicker.launch(arrayOf("application/zip", "application/octet-stream")) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Sticker Pack ZIP Import", color = Gold) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                FilterChip(selected = !favoritesOnly, onClick = { favoritesOnly = false }, label = { Text("အားလုံး") })
                FilterChip(selected = favoritesOnly, onClick = { favoritesOnly = true }, label = { Text("အကြိုက်ဆုံး") })
            }
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(selected = selectedCategory == "All", onClick = { selectedCategory = "All" }, label = { Text("Category အားလုံး") })
                library.map { it.category }.distinct().forEach { itemCategory ->
                    FilterChip(
                        selected = selectedCategory == itemCategory,
                        onClick = { selectedCategory = itemCategory },
                        label = { Text(itemCategory) }
                    )
                }
            }
            OutlinedTextField(
                value = renameFrom,
                onValueChange = { renameFrom = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("ပြောင်းမည့် Pack အမည်ဟောင်း") },
                singleLine = true
            )
            OutlinedTextField(
                value = renameTo,
                onValueChange = { renameTo = it.take(32) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Pack အမည်အသစ်") },
                singleLine = true
            )
            Button(
                onClick = {
                    val old = renameFrom.trim()
                    val new = renameTo.trim()
                    if (old.isNotBlank() && new.isNotBlank()) {
                        library = library.map { if (it.pack.equals(old, true)) it.copy(pack = new) else it }
                        writePack(context, library)
                        renameFrom = ""
                        renameTo = ""
                    }
                },
                enabled = renameFrom.isNotBlank() && renameTo.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
            ) { Text("Pack အမည်ပြောင်းရန်") }

            val visible = library.filter { sticker ->
                val matchesSearch = search.isBlank() ||
                    sticker.pack.contains(search, true) || sticker.category.contains(search, true) ||
                    sticker.uri.substringAfterLast('/').contains(search, true)
                matchesSearch && (selectedCategory == "All" || sticker.category == selectedCategory) && (!favoritesOnly || sticker.favorite)
            }
            Text("သိမ်းထားသော Sticker များ: ${library.size}", color = Gold, modifier = Modifier.padding(vertical = 6.dp))
            if (visible.isEmpty()) {
                Text(
                    if (library.isEmpty()) "Sticker မရှိသေးပါ။ Editor မှာ ပုံဖန်တီးပြီး Save လုပ်ပါ။" else "ရှာဖွေမှုနဲ့ကိုက်ညီတဲ့ Sticker မတွေ့ပါ။",
                    color = Color.Gray,
                    modifier = Modifier.fillMaxWidth().padding(24.dp)
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    visible.forEach { sticker ->
                    Row(
                        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StickerThumbnail(sticker.uri)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(sticker.pack, color = Gold, fontWeight = FontWeight.Bold)
                            Text(sticker.category, color = Cream, fontSize = 11.sp)
                            Text(sticker.uri.substringAfterLast('/'), color = Color.Gray, fontSize = 9.sp)
                        }
                        TextButton(onClick = {
                            library = library.map {
                                if (it.uri == sticker.uri) it.copy(favorite = !it.favorite) else it
                            }
                            writePack(context, library)
                        }) { Text(if (sticker.favorite) "★" else "☆", color = Gold) }
                        TextButton(onClick = {
                            library = library.filterNot { it.uri == sticker.uri }
                            writePack(context, library)
                            runCatching { context.contentResolver.delete(Uri.parse(sticker.uri), null, null) }
                        }) { Text("ဖယ်ရှား", color = Gold) }
                    }
                    }
                }
            }
            val packNames = library.map { it.pack }.distinct()
            if (packNames.isNotEmpty()) {
                Text("WhatsApp Sticker Pack", color = Gold)
                packNames.forEach { name ->
                    val staticEligible = library.filter { it.pack == name && it.mimeType == "image/webp" && !it.animated }
                    val animatedEligible = library.filter { it.pack == name && it.mimeType == "image/webp" && it.animated }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(name, color = Cream)
                            Text("Static ${staticEligible.size}/30 • Animated ${animatedEligible.size}/30", color = Color.Gray, fontSize = 10.sp)
                        }
                        TextButton(
                            onClick = { launchWhatsAppPack(context, name, library, false) },
                            enabled = staticEligible.size in 3..30
                        ) { Text("Static", color = Gold) }
                        TextButton(
                            onClick = { launchWhatsAppPack(context, name, library, true) },
                            enabled = animatedEligible.size in 3..30
                        ) { Text("Animated", color = Gold) }
                        TextButton(onClick = {
                            pendingExportPack = name
                            exportPackPicker.launch("${name.replace(Regex("[^A-Za-z0-9_-]"), "_")}.freepix.zip")
                        }) { Text("ZIP Export", color = Gold) }
                        TextButton(onClick = {
                            val removed = library.filter { it.pack == name }
                            library = library.filterNot { it.pack == name }
                            writePack(context, library)
                            removed.forEach { item -> runCatching { context.contentResolver.delete(Uri.parse(item.uri), null, null) } }
                        }) { Text("ဖျက်ရန်", color = Gold) }
                    }
                }
            }
            }
        }
        Text(
            "Local storage • Offline-first",
            color = Color.Gray,
            fontSize = 10.sp,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

@Composable
private fun StickerThumbnail(uri: String) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(null, uri) {
        value = withContext(Dispatchers.IO) {
            runCatching { decodeSampledBitmap(context, Uri.parse(uri), maxDimension = 128) }.getOrNull()
        }
    }
    DisposableEffect(bitmap) {
        val ownedBitmap = bitmap
        onDispose { ownedBitmap?.let { if (!it.isRecycled) it.recycle() } }
    }
    if (bitmap != null) {
        Image(
            bitmap!!.asImageBitmap(),
            contentDescription = "Sticker thumbnail",
            modifier = Modifier.size(56.dp).background(Panel, RoundedCornerShape(8.dp)),
            contentScale = ContentScale.Fit
        )
    } else {
        Box(
            Modifier.size(56.dp).background(Color(0xFF252525), RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center
        ) { Text("FP", color = Gold, fontSize = 12.sp) }
    }
}

@Composable
private fun EditorSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().background(Panel, RoundedCornerShape(12.dp)).padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, color = Gold, fontWeight = FontWeight.Bold, fontSize = 11.sp, modifier = Modifier.weight(1f))
            TextButton(onClick = { expanded = !expanded }) {
                Text(if (expanded) "ပိတ်ရန်" else "ဖွင့်ရန်", color = Gold)
            }
        }
        AnimatedVisibility(visible = expanded) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), content = content)
        }
    }
}

private fun decodeSampledBitmap(context: android.content.Context, uri: Uri, maxDimension: Int = 2048): Bitmap? {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (bounds.outWidth / sample > maxDimension || bounds.outHeight / sample > maxDimension) {
        sample *= 2
    }
    val options = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.ARGB_8888
    }
    return context.contentResolver.openInputStream(uri)?.use {
        BitmapFactory.decodeStream(it, null, options)
    }
}

private fun removeFlatBackground(source: Bitmap): Bitmap {
    val width = source.width
    val height = source.height
    if (width < 2 || height < 2) return source
    val pixels = IntArray(width * height)
    source.getPixels(pixels, 0, width, 0, 0, width, height)
    val corners = intArrayOf(pixels[0], pixels[width - 1], pixels[(height - 1) * width], pixels[height * width - 1])
    val bgR = corners.map { android.graphics.Color.red(it) }.average().toInt()
    val bgG = corners.map { android.graphics.Color.green(it) }.average().toInt()
    val bgB = corners.map { android.graphics.Color.blue(it) }.average().toInt()
    val cornerSpread = corners.maxOf { color ->
        val dr = android.graphics.Color.red(color) - bgR
        val dg = android.graphics.Color.green(color) - bgG
        val db = android.graphics.Color.blue(color) - bgB
        dr * dr + dg * dg + db * db
    }
    if (cornerSpread > 90 * 90) return source.copy(Bitmap.Config.ARGB_8888, true)
    val visited = ByteArray(pixels.size)
    val queue = IntArray(pixels.size)
    var head = 0
    var tail = 0
    val thresholdSquared = 72 * 72
    fun addIfBackground(index: Int) {
        if (index !in pixels.indices || visited[index].toInt() != 0) return
        visited[index] = 1
        val color = pixels[index]
        if (android.graphics.Color.alpha(color) == 0) return
        val dr = android.graphics.Color.red(color) - bgR
        val dg = android.graphics.Color.green(color) - bgG
        val db = android.graphics.Color.blue(color) - bgB
        if (dr * dr + dg * dg + db * db <= thresholdSquared) {
            pixels[index] = android.graphics.Color.TRANSPARENT
            queue[tail++] = index
        }
    }
    for (x in 0 until width) {
        addIfBackground(x)
        addIfBackground((height - 1) * width + x)
    }
    for (y in 0 until height) {
        addIfBackground(y * width)
        addIfBackground(y * width + width - 1)
    }
    while (head < tail) {
        val index = queue[head++]
        val x = index % width
        if (x > 0) addIfBackground(index - 1)
        if (x < width - 1) addIfBackground(index + 1)
        if (index >= width) addIfBackground(index - width)
        if (index < pixels.size - width) addIfBackground(index + width)
    }
    return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
        setPixels(pixels, 0, width, 0, 0, width, height)
    }
}

private fun renderSticker(source: Bitmap, caption: String, captionSize: Float, captionColor: Int, captionY: Float, outline: Int, square: Boolean, cutout: Boolean, eraseMarks: List<EraserMark>, borderWidth: Int, borderColor: Int): Bitmap {
    val output = Bitmap.createBitmap(512, 512, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(output)
    val prepared = if (cutout) removeFlatBackground(source) else source
    var crop: Bitmap? = null
    var scaled: Bitmap? = null
    try {
        val base = if (square) {
            val side = minOf(prepared.width, prepared.height)
            Bitmap.createBitmap(prepared, (prepared.width - side) / 2, (prepared.height - side) / 2, side, side).also { crop = it }
        } else prepared
        scaled = Bitmap.createScaledBitmap(base, 512, 512, true)
        val stickerBitmap = scaled
        if (borderWidth > 0) {
            val alpha = stickerBitmap.extractAlpha()
            try {
                val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    colorFilter = android.graphics.PorterDuffColorFilter(borderColor, android.graphics.PorterDuff.Mode.SRC_IN)
                }
                for (dx in -borderWidth..borderWidth) {
                    for (dy in -borderWidth..borderWidth) {
                        if (dx * dx + dy * dy <= borderWidth * borderWidth) {
                            canvas.drawBitmap(alpha, dx.toFloat(), dy.toFloat(), borderPaint)
                        }
                    }
                }
            } finally {
                alpha.recycle()
            }
        }
        canvas.drawBitmap(stickerBitmap, 0f, 0f, Paint(Paint.ANTI_ALIAS_FLAG))
        if (eraseMarks.isNotEmpty()) {
            val clearPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
            }
            eraseMarks.forEach { mark -> canvas.drawCircle(mark.x, mark.y, mark.radius, clearPaint) }
            clearPaint.xfermode = null
        }
        if (caption.isNotBlank()) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                textAlign = Paint.Align.CENTER
                textSize = captionSize
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                style = Paint.Style.STROKE
                strokeWidth = outline.toFloat().coerceAtLeast(2f)
                color = android.graphics.Color.BLACK
            }
            canvas.drawText(caption, 256f, captionY, paint)
            paint.style = Paint.Style.FILL
            paint.color = captionColor
            canvas.drawText(caption, 256f, captionY, paint)
        }
        return output
    } catch (error: Throwable) {
        output.recycle()
        throw error
    } finally {
        scaled?.takeIf { it !== crop && it !== prepared && !it.isRecycled }?.recycle()
        crop?.takeIf { !it.isRecycled }?.recycle()
        if (prepared !== source && !prepared.isRecycled) prepared.recycle()
    }
}

private fun exportPng(context: android.content.Context, bitmap: Bitmap): Uri? = runCatching {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "freepix_" + System.currentTimeMillis() + ".png")
        put(MediaStore.Images.Media.MIME_TYPE, "image/png")
        if (Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FREEPIX")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    val ok = resolver.openOutputStream(uri)?.use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) } ?: false
    if (!ok) {
        resolver.delete(uri, null, null)
        return null
    }
    if (Build.VERSION.SDK_INT >= 29) {
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    }
    uri
}.getOrNull()

@Composable
private fun AnimatedGifPreview(uri: Uri, durationMillis: Int) {
    val context = LocalContext.current
    val movie = remember(uri) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { Movie.decodeStream(it) }
        }.getOrNull()
    }
    var frameTime by remember(uri) { mutableIntStateOf(0) }
    LaunchedEffect(movie, durationMillis) {
        if (movie != null) {
            while (true) {
                frameTime = (frameTime + 100) % durationMillis.coerceAtLeast(100)
                delay(100)
            }
        }
    }
    val bitmap = remember(movie, frameTime) {
        movie?.let {
            val width = it.width().coerceAtLeast(1)
            val height = it.height().coerceAtLeast(1)
            Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888).also { output ->
                val canvas = android.graphics.Canvas(output)
                canvas.drawColor(android.graphics.Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR)
                it.setTime(frameTime)
                val scale = minOf(256f / width, 256f / height)
                val left = (256f - width * scale) / 2f
                val top = (256f - height * scale) / 2f
                canvas.save()
                canvas.translate(left, top)
                canvas.scale(scale, scale)
                it.draw(canvas, 0f, 0f)
                canvas.restore()
            }
        }
    }
    DisposableEffect(bitmap) {
        onDispose { if (bitmap != null && !bitmap.isRecycled) bitmap.recycle() }
    }
    if (bitmap != null) {
        Image(bitmap.asImageBitmap(), "Animated GIF preview", Modifier.fillMaxWidth().height(150.dp), contentScale = ContentScale.Fit)
    } else {
        Text("GIF Preview မရနိုင်ပါ", color = Color.Gray, fontSize = 10.sp)
    }
}

private fun exportPackZip(
    context: android.content.Context,
    packName: String,
    library: List<SavedSticker>,
    destination: Uri
): Boolean = runCatching {
    val items = library.filter { it.pack == packName }
    if (items.isEmpty() || items.size > 120) return false
    val manifest = JSONObject().put("formatVersion", 1).put("packName", packName)
    val manifestItems = JSONArray()
    var totalBytes = 0L
    val output = context.contentResolver.openOutputStream(destination) ?: return false
    ZipOutputStream(output).use { zip ->
        items.forEachIndexed { index, item ->
            val bytes = context.contentResolver.openInputStream(Uri.parse(item.uri))?.use { it.readBytes() } ?: return false
            val extension = when (item.mimeType) { "image/webp" -> "webp"; "image/gif" -> "gif"; else -> "png" }
            val maxBytes = if (item.mimeType == "image/gif") 10 * 1024 * 1024 else 512 * 1024
            if (bytes.isEmpty() || bytes.size > maxBytes) return false
            totalBytes += bytes.size
            if (totalBytes > 20L * 1024L * 1024L) return false
            val entryName = "stickers/$index.$extension"
            zip.putNextEntry(ZipEntry(entryName))
            zip.write(bytes)
            zip.closeEntry()
            manifestItems.put(
                JSONObject()
                    .put("entry", entryName)
                     .put("mimeType", item.mimeType)
                    .put("animated", item.animated)
                    .put("category", item.category)
                    .put("favorite", item.favorite)
            )
        }
        manifest.put("stickers", manifestItems)
        zip.putNextEntry(ZipEntry("manifest.json"))
        zip.write(manifest.toString().toByteArray(Charsets.UTF_8))
        zip.closeEntry()
    }
    true
}.getOrDefault(false)

private fun importPackZip(
    context: android.content.Context,
    source: Uri,
    existing: List<SavedSticker>
): List<SavedSticker>? = runCatching {
    val entries = linkedMapOf<String, ByteArray>()
    var total = 0L
    val input = context.contentResolver.openInputStream(source) ?: return null
    ZipInputStream(input).use { zip ->
        while (true) {
            val entry = zip.nextEntry ?: break
            if (entry.isDirectory) continue
            if (entry.name.startsWith("/") || entry.name.contains("..") || entry.name !in listOf("manifest.json") && !entry.name.startsWith("stickers/")) return null
            if (entries.size >= 122) return null
            val bytes = ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            while (true) {
                val count = zip.read(buffer)
                if (count < 0) break
                total += count
                if (total > 20L * 1024L * 1024L) return null
                bytes.write(buffer, 0, count)
            }
            entries[entry.name] = bytes.toByteArray()
            zip.closeEntry()
        }
    }
    val manifestBytes = entries["manifest.json"] ?: return null
    val manifest = JSONObject(String(manifestBytes, Charsets.UTF_8))
    if (manifest.optInt("formatVersion", 0) != 1) return null
    val baseName = manifest.optString("packName").trim().take(32)
    if (baseName.isBlank()) return null
    val array = manifest.optJSONArray("stickers") ?: return null
    if (array.length() !in 1..120) return null
    val occupied = existing.map { it.pack }.toSet()
    var packName = baseName
    var suffix = 2
    while (packName in occupied) {
        val tail = " ($suffix)"
        packName = baseName.take(32 - tail.length) + tail
        suffix++
        if (suffix > 100) return null
    }
    data class ImportItem(val bytes: ByteArray, val mime: String, val category: String, val favorite: Boolean, val animated: Boolean)
    val ready = mutableListOf<ImportItem>()
    for (i in 0 until array.length()) {
        val item = array.optJSONObject(i) ?: return null
        val entryName = item.optString("entry")
        if (!entryName.startsWith("stickers/") || entryName.contains("..")) return null
        val bytes = entries[entryName] ?: return null
        val mime = item.optString("mimeType")
        val animated = item.optBoolean("animated", false)
        val maxBytes = when { mime == "image/gif" -> 10 * 1024 * 1024; mime == "image/webp" && animated -> 500 * 1024; else -> 512 * 1024 }
        if (mime !in setOf("image/png", "image/webp", "image/gif") || bytes.isEmpty() || bytes.size > maxBytes) return null
        if (mime == "image/gif") {
            val movie = Movie.decodeByteArray(bytes, 0, bytes.size) ?: return null
            if (movie.width() != 512 || movie.height() != 512) return null
        } else {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth != 512 || bounds.outHeight != 512) return null
        }
        ready += ImportItem(bytes, mime, item.optString("category", "General").take(24), item.optBoolean("favorite", false), animated)
    }
    val saved = mutableListOf<SavedSticker>()
    ready.forEachIndexed { index, item ->
        val ext = when (item.mime) { "image/webp" -> "webp"; "image/gif" -> "gif"; else -> "png" }
        val uri = saveStickerBytes(context, "freepix_import_${System.currentTimeMillis()}_$index.$ext", item.mime, item.bytes)
            ?: run {
                saved.forEach { context.contentResolver.delete(Uri.parse(it.uri), null, null) }
                return null
            }
        saved += SavedSticker(packName, uri.toString(), item.category, item.favorite, item.mime, item.animated)
    }
    saved
}.getOrNull()

private fun saveStickerBytes(
    context: android.content.Context,
    fileName: String,
    mimeType: String,
    bytes: ByteArray
): Uri? = runCatching {
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
        put(MediaStore.Images.Media.MIME_TYPE, mimeType)
        if (Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FREEPIX")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    val success = resolver.openOutputStream(uri)?.use {
        it.write(bytes)
        true
    } ?: false
    if (!success) {
        resolver.delete(uri, null, null)
        return null
    }
    if (Build.VERSION.SDK_INT >= 29) {
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    }
    uri
}.getOrNull()

private fun launchWhatsAppPack(
    context: android.content.Context,
    packName: String,
    stickers: List<SavedSticker>,
    animated: Boolean
) {
    val packItems = stickers.filter { it.pack == packName && it.mimeType == "image/webp" && it.animated == animated }
    if (packItems.size !in 3..30) {
        Toast.makeText(context, "WhatsApp Pack တစ်ခုတွင် WEBP Sticker ၃ ခုမှ ၃၀ ခုအထိ လိုအပ်သည်", Toast.LENGTH_LONG).show()
        return
    }
    val id = whatsappPackId(packName, animated)
    val intent = Intent("com.whatsapp.intent.action.ENABLE_STICKER_PACK").apply {
        setPackage("com.whatsapp")
        putExtra("sticker_pack_id", id)
        putExtra("sticker_pack_authority", WhatsAppStickerProvider.AUTHORITY)
        putExtra("sticker_pack_name", packName)
    }
    runCatching { context.startActivity(intent) }.onFailure {
        Toast.makeText(context, "WhatsApp မတွေ့ပါ သို့မဟုတ် Pack ကို မထည့်နိုင်ပါ", Toast.LENGTH_LONG).show()
    }
}

private fun whatsappPackId(name: String, animated: Boolean): String {
    val slug = name.lowercase().replace(Regex("[^a-z0-9]+"), "_").trim('_').take(28).ifBlank { "pack" }
    return "fp_${slug}_${name.hashCode().toUInt().toString(36)}_${if (animated) "anim" else "static"}"
}

private fun hasTransparentPixels(bitmap: Bitmap): Boolean {
    val row = IntArray(bitmap.width)
    for (y in 0 until bitmap.height) {
        bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
        if (row.any { android.graphics.Color.alpha(it) < 255 }) return true
    }
    return false
}

private fun exportWebp(context: android.content.Context, bitmap: Bitmap, maxByteCount: Long = 512L * 1024L): Uri? = runCatching {
    if (bitmap.width != 512 || bitmap.height != 512) return null
    var encoded: ByteArray? = null
    for (quality in 95 downTo 5 step 5) {
        val bytes = ByteArrayOutputStream().use { stream ->
            bitmap.compress(Bitmap.CompressFormat.WEBP, quality, stream)
            stream.toByteArray()
        }
        if (bytes.isNotEmpty() && bytes.size.toLong() <= maxByteCount) {
            encoded = bytes
            break
        }
    }
    val data = encoded ?: return null
    val validation = StickerExportRules.validateStatic(
        bitmap.width, bitmap.height, data.size.toLong(), StickerExportFormat.WEBP,
        hasTransparency = hasTransparentPixels(bitmap),
        maxByteCount = maxByteCount
    )
    if (!validation.valid) return null
    val values = ContentValues().apply {
        put(MediaStore.Images.Media.DISPLAY_NAME, "freepix_" + System.currentTimeMillis() + ".webp")
        put(MediaStore.Images.Media.MIME_TYPE, "image/webp")
        if (Build.VERSION.SDK_INT >= 29) {
            put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FREEPIX")
            put(MediaStore.Images.Media.IS_PENDING, 1)
        }
    }
    val resolver = context.contentResolver
    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values) ?: return null
    val written = resolver.openOutputStream(uri)?.use { output ->
        output.write(data)
        true
    } ?: false
    if (!written) {
        resolver.delete(uri, null, null)
        return null
    }
    if (Build.VERSION.SDK_INT >= 29) {
        resolver.update(uri, ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }, null, null)
    }
    uri
}.getOrNull()

private fun readPack(context: android.content.Context): List<SavedSticker> = runCatching {
    val stored = context.getSharedPreferences("freepix", 0).getString("stickers", "[]") ?: "[]"
    val array = JSONArray(stored)
    (0 until array.length()).map {
        val item = array.getJSONObject(it)
        SavedSticker(
            item.getString("pack"),
            item.getString("uri"),
            item.optString("category", "General"),
            item.optBoolean("favorite", false),
            item.optString("mimeType", "image/png"),
            item.optBoolean("animated", false)
        )
    }
}.getOrDefault(emptyList())

private fun writePack(context: android.content.Context, items: List<SavedSticker>) {
    val array = JSONArray()
    items.forEach {
        array.put(
            JSONObject()
                .put("pack", it.pack)
                .put("uri", it.uri)
                .put("category", it.category)
                .put("favorite", it.favorite)
                .put("mimeType", it.mimeType)
                .put("animated", it.animated)
        )
    }
    context.getSharedPreferences("freepix", 0).edit().putString("stickers", array.toString()).apply()
}
