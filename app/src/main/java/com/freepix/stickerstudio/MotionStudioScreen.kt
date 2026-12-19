package com.freepix.stickerstudio

import android.graphics.Bitmap
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.freepix.stickerstudio.core.MotionPoint
import com.freepix.stickerstudio.core.MotionPathEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun MotionStudioScreen(sticker: Bitmap?, onSaved: (Uri, String) -> Unit = { _, _ -> }) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var points by remember { mutableStateOf(listOf<MotionPoint>()) }
    var duration by remember { mutableFloatStateOf(1800f) }
    var scale by remember { mutableFloatStateOf(0.8f) }
    var rotateAlongPath by remember { mutableStateOf(false) }
    var exporting by remember { mutableStateOf(false) }
    var previewPlaying by remember { mutableStateOf(false) }
    val previewProgress = remember { Animatable(0f) }
    val stickerImage = remember(sticker) { sticker?.asImageBitmap() }
    LaunchedEffect(previewPlaying, duration) {
        if (previewPlaying && points.size >= 2 && sticker != null) {
            while (true) {
                previewProgress.snapTo(0f)
                previewProgress.animateTo(1f, tween(duration.toInt(), easing = LinearEasing))
            }
        } else {
            previewProgress.stop()
        }
    }
    var lastSavedUri by remember { mutableStateOf<Uri?>(null) }
    var lastSavedMime by remember { mutableStateOf("image/gif") }

    Column(
        Modifier.fillMaxSize().background(Color(0xFF090909)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("MOTION PATH STUDIO", color = Color(0xFFD6B36A), fontSize = 19.sp)
        Text("အောက်က Canvas ပေါ်မှာ Sticker သွားမယ့်လမ်းကြောင်းကို လက်နဲ့ဆွဲပါ။", color = Color(0xFFE8E1D2), fontSize = 12.sp)
        Canvas(
            Modifier.fillMaxWidth().weight(1f).background(Color(0xFF171717), RoundedCornerShape(18.dp))
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragStart = { start ->
                            points = listOf(MotionPoint(
                                (start.x / size.width).coerceIn(0f, 1f),
                                (start.y / size.height).coerceIn(0f, 1f)
                            ))
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            val next = MotionPoint(
                                (change.position.x / size.width).coerceIn(0f, 1f),
                                (change.position.y / size.height).coerceIn(0f, 1f)
                            )
                            if (points.size < 100) points = points + next
                        }
                    )
                }
        ) {
            if (points.isNotEmpty()) {
                val path = Path().apply {
                    moveTo(points.first().x * size.width, points.first().y * size.height)
                    points.drop(1).forEach { lineTo(it.x * size.width, it.y * size.height) }
                }
                drawPath(path, Color(0xFFD6B36A), style = androidx.compose.ui.graphics.drawscope.Stroke(width = 5f))
                drawCircle(Color.White, radius = 8f, center = Offset(points.first().x * size.width, points.first().y * size.height))
                drawCircle(Color(0xFFD6B36A), radius = 9f, center = Offset(points.last().x * size.width, points.last().y * size.height))
                if (stickerImage != null && points.size >= 2) {
                    val point = MotionPathEngine.sample(points, previewProgress.value)
                    val ratio = minOf(0.42f, 0.34f * 512f / maxOf(stickerImage.width, stickerImage.height).toFloat()) * scale
                    val imageWidth = (stickerImage.width * ratio).toInt().coerceAtLeast(1)
                    val imageHeight = (stickerImage.height * ratio).toInt().coerceAtLeast(1)
                    val center = Offset(point.x * size.width, point.y * size.height)
                    withTransform({
                        if (rotateAlongPath) rotate(MotionPathEngine.angleDegrees(points, previewProgress.value), center)
                    }) {
                        drawImage(
                            stickerImage,
                            dstOffset = IntOffset((center.x - imageWidth / 2f).toInt(), (center.y - imageHeight / 2f).toInt()),
                            dstSize = IntSize(imageWidth, imageHeight)
                        )
                    }
                }
            }
        }
        Text("ကြာချိန်: ${duration.toInt()} ms", color = Color(0xFFE8E1D2))
        Slider(value = duration, onValueChange = { duration = it }, valueRange = 500f..5000f)
        Text("Sticker အရွယ်: ${(scale * 100).toInt()}%", color = Color(0xFFE8E1D2))
        Slider(value = scale, onValueChange = { scale = it }, valueRange = 0.25f..1.5f)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = rotateAlongPath, onCheckedChange = { rotateAlongPath = it })
            Text("လမ်းကြောင်းအတိုင်း လှည့်မယ်", color = Color(0xFFE8E1D2))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { previewPlaying = !previewPlaying },
                enabled = points.size >= 2 && sticker != null,
                modifier = Modifier.weight(1f)
            ) { Text(if (previewPlaying) "Stop Preview" else "Preview") }
            OutlinedButton(onClick = { points = emptyList(); previewPlaying = false }, modifier = Modifier.weight(1f)) {
                Text("လမ်းကြောင်းဖျက်", color = Color(0xFFD6B36A))
            }
            Button(
                onClick = {
                    val image = sticker?.copy(Bitmap.Config.ARGB_8888, false)
                    if (image == null || points.size < 2) {
                        image?.recycle()
                        Toast.makeText(context, "Sticker ပုံနဲ့ လမ်းကြောင်းအရင်ရွေးပါ", Toast.LENGTH_SHORT).show()
                    } else {
                        scope.launch {
                            exporting = true
                            val saved = try {
                                withContext(Dispatchers.IO) {
                                    MotionPathProcessor.exportGif(context, image, points, duration.toInt(), scale, rotateAlongPath)
                                }
                            } finally {
                                if (!image.isRecycled) image.recycle()
                                exporting = false
                            }
                            if (saved != null) {
                                lastSavedUri = saved
                                lastSavedMime = "image/gif"
                                onSaved(saved, "image/gif")
                            }
                            Toast.makeText(
                                context,
                                if (saved != null) "Motion GIF ကို Pictures/FREEPIX ထဲသိမ်းပြီးပါပြီ" else "Motion GIF Export မအောင်မြင်ပါ",
                                Toast.LENGTH_LONG
                            ).show()
                        }
                    }
                },
                enabled = !exporting && sticker != null && points.size >= 2,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD6B36A), contentColor = Color(0xFF090909))
            ) { Text(if (exporting) "Export လုပ်နေသည်..." else "Motion GIF Export") }
        }
        OutlinedButton(
            onClick = {
                val image = sticker?.copy(Bitmap.Config.ARGB_8888, false)
                if (image != null && points.size >= 2) {
                    scope.launch {
                        exporting = true
                        val saved = try {
                            withContext(Dispatchers.IO) {
                                MotionPathProcessor.exportAnimatedWebp(context, image, points, duration.toInt(), scale, rotateAlongPath)
                            }
                        } finally {
                            if (!image.isRecycled) image.recycle()
                            exporting = false
                        }
                        if (saved != null) {
                            lastSavedUri = saved
                            lastSavedMime = "image/webp"
                            onSaved(saved, "image/webp")
                        }
                        Toast.makeText(
                            context,
                            if (saved != null) "Animated WEBP ကို Pictures/FREEPIX ထဲသိမ်းပြီးပါပြီ" else "WEBP Export မအောင်မြင်ပါ။ 500 KB အောက်ရောက်ရန် Scale သို့မဟုတ် Duration လျှော့ပါ",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            },
            enabled = !exporting && sticker != null && points.size >= 2,
            modifier = Modifier.fillMaxWidth()
        ) { Text("Animated WEBP Export (WhatsApp)", color = Color(0xFFD6B36A)) }
        if (lastSavedUri != null) {
            OutlinedButton(
                onClick = {
                    val send = Intent(Intent.ACTION_SEND).apply {
                        type = lastSavedMime
                        putExtra(Intent.EXTRA_STREAM, lastSavedUri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(send, "Share motion sticker"))
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Motion Sticker Share", color = Color(0xFFD6B36A)) }
        }
    }
}
