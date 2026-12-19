package com.freepix.stickerstudio

import android.content.ContentValues
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import android.widget.Toast

private val Ink = Color(0xFF090909)
private val Panel = Color(0xFF171717)
private val Gold = Color(0xFFD6B36A)
private val SoftText = Color(0xFFE8E1D2)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { MaterialTheme { FreePixHome() } }
    }
}

@Composable
private fun FreePixHome() {
    val context = LocalContext.current
    var selectedUri by remember { mutableStateOf<Uri?>(null) }
    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri -> selectedUri = uri }

    val bitmap: Bitmap? = remember(selectedUri) {
        selectedUri?.let { uri ->
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    BitmapFactory.decodeStream(input)
                }
            }.getOrNull()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().background(Ink).padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "FREEPIX",
            color = Gold,
            fontSize = 30.sp,
            fontWeight = FontWeight.Black,
            letterSpacing = 5.sp
        )
        Text(
            text = "STICKER STUDIO",
            color = SoftText,
            fontSize = 12.sp,
            letterSpacing = 3.sp
        )
        Spacer(Modifier.height(28.dp))
        Column(
            modifier = Modifier.fillMaxWidth().weight(1f)
                .background(Panel, RoundedCornerShape(22.dp)).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            if (bitmap != null) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = "Selected image preview",
                    modifier = Modifier.fillMaxWidth().height(280.dp),
                    contentScale = ContentScale.Fit
                )
            } else {
                Text("YOUR STICKER CANVAS", color = Gold, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(10.dp))
                Text("Import an image to begin.", color = SoftText)
            }
        }
        Spacer(Modifier.height(18.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Button(
                onClick = { imagePicker.launch("image/*") },
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = Gold, contentColor = Ink)
            ) { Text("Import image", fontWeight = FontWeight.Bold) }
            OutlinedButton(
                onClick = {
                    if (bitmap == null) {
                        Toast.makeText(context, "Import an image first", Toast.LENGTH_SHORT).show()
                    } else {
                        val values = ContentValues().apply {
                            put(MediaStore.Images.Media.DISPLAY_NAME, "freepix_sticker_${System.currentTimeMillis()}.png")
                            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/FREEPIX")
                                put(MediaStore.Images.Media.IS_PENDING, 1)
                            }
                        }
                        val resolver = context.contentResolver
                        val outputUri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        val saved = outputUri?.let { uri ->
                            runCatching {
                                resolver.openOutputStream(uri)?.use { stream ->
                                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, stream)
                                } ?: false
                            }.getOrDefault(false)
                        } ?: false
                        if (saved && outputUri != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            val done = ContentValues().apply { put(MediaStore.Images.Media.IS_PENDING, 0) }
                            resolver.update(outputUri, done, null, null)
                        }
                        Toast.makeText(
                            context,
                            if (saved) "Image exported to Pictures/FREEPIX" else "Export failed",
                            Toast.LENGTH_LONG
                        ).show()
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = bitmap != null
            ) { Text("Export PNG", color = Gold) }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "V1 foundation • More editor and sticker-pack features are under development",
            color = Color(0xFF9B9488),
            fontSize = 11.sp
        )
    }
}
