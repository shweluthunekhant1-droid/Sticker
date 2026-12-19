package com.freepix.stickerstudio
import android.content.ContentValues
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Paint
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject

private val Ink = Color(0xFF090909)
private val Panel = Color(0xFF171717)
private val Gold = Color(0xFFD6B36A)
private val Cream = Color(0xFFE8E1D2)

class MainActivity : ComponentActivity() {
 override fun onCreate(savedInstanceState: Bundle?) { super.onCreate(savedInstanceState); setContent { MaterialTheme { StudioScreen() } } }
}
private data class SavedSticker(val pack: String, val uri: String)

@Composable private fun StudioScreen() {
 val context = LocalContext.current
 var source by remember { mutableStateOf<Uri?>(null) }
 var caption by remember { mutableStateOf("") }
 var outline by remember { mutableFloatStateOf(5f) }
 var square by remember { mutableStateOf(true) }
 var packName by remember { mutableStateOf("My Stickers") }
 var library by remember { mutableStateOf(readPack(context)) }
 var showLibrary by remember { mutableStateOf(false) }
 var previous by remember { mutableStateOf("") }
 var redo by remember { mutableStateOf("") }
 val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { source = it }
 val preview = remember(source, caption, outline, square) {
  source?.let { uri -> runCatching {
   val raw = context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) } ?: error("Image unavailable")
   renderSticker(raw, caption, outline.toInt(), square)
  }.getOrNull() }
 }
 Column(Modifier.fillMaxSize().background(Ink).padding(16.dp)) {
  Text("FREEPIX", color=Gold, fontSize=28.sp, fontWeight=FontWeight.Black, letterSpacing=5.sp)
  Text("STICKER STUDIO", color=Cream, fontSize=11.sp, letterSpacing=3.sp)
  Spacer(Modifier.height(12.dp))
  Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
   FilterChip(selected=!showLibrary, onClick={showLibrary=false}, label={Text("EDITOR")})
   FilterChip(selected=showLibrary, onClick={showLibrary=true}, label={Text("MY PACK")})
  }
  if (!showLibrary) {
   Column(Modifier.weight(1f), verticalArrangement=Arrangement.spacedBy(8.dp)) {
    Box(Modifier.fillMaxWidth().weight(1f).background(Panel, RoundedCornerShape(18.dp)).padding(12.dp), contentAlignment=Alignment.Center) {
     if (preview != null) Image(preview.asImageBitmap(), "Sticker preview", Modifier.fillMaxSize(), contentScale=ContentScale.Fit)
     else Text("ပုံရွေးပြီး Sticker စတင်ဖန်တီးပါ", color=Gold)
    }
    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
     Button(onClick={picker.launch("image/*")}, modifier=Modifier.weight(1f), colors=ButtonDefaults.buttonColors(containerColor=Gold, contentColor=Ink)) { Text("ပုံရွေးရန်") }
     OutlinedButton(onClick={square=!square}, modifier=Modifier.weight(1f)) { Text(if(square) "Square crop: ON" else "Square crop: OFF", color=Gold) }
    }
    OutlinedTextField(value=caption, onValueChange={previous=caption; caption=it.take(40); redo=""}, modifier=Modifier.fillMaxWidth(), label={Text("Sticker စာသား")}, singleLine=true)
    Row(verticalAlignment=Alignment.CenterVertically) {
     Text("Outline", color=Cream)
     Slider(value=outline, onValueChange={outline=it}, valueRange=0f..24f, modifier=Modifier.weight(1f))
     Text(outline.toInt().toString(), color=Gold)
    }
    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
     OutlinedButton(onClick={redo=caption; caption=previous}, enabled=previous.isNotEmpty(), modifier=Modifier.weight(1f)) { Text("Undo") }
     OutlinedButton(onClick={previous=caption; caption=redo; redo=""}, enabled=redo.isNotEmpty(), modifier=Modifier.weight(1f)) { Text("Redo") }
     Button(onClick={
      preview?.let { image -> exportPng(context,image)?.let { uri ->
       library=library+SavedSticker(packName,uri.toString()); writePack(context,library)
       Toast.makeText(context,"Pictures/FREEPIX ထဲ သိမ်းပြီးပါပြီ",Toast.LENGTH_SHORT).show()
      } }
     }, enabled=preview!=null, modifier=Modifier.weight(1f), colors=ButtonDefaults.buttonColors(containerColor=Gold,contentColor=Ink)) { Text("Save PNG") }
    }
    OutlinedButton(onClick={
     val uri=preview?.let { exportPng(context,it) }
     if(uri!=null) {
      val send=Intent(Intent.ACTION_SEND).apply { type="image/png"; putExtra(Intent.EXTRA_STREAM,uri); addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
      context.startActivity(Intent.createChooser(send,"Share sticker"))
     }
    }, enabled=preview!=null, modifier=Modifier.fillMaxWidth()) { Text("Telegram / WhatsApp သို့ Share",color=Gold) }
   }
  } else {
   OutlinedTextField(value=packName,onValueChange={packName=it.take(32)},modifier=Modifier.fillMaxWidth(),label={Text("Pack အမည်")},singleLine=true)
   Text("သိမ်းထားသော Sticker များ",color=Gold,modifier=Modifier.padding(vertical=8.dp))
   LazyColumn(verticalArrangement=Arrangement.spacedBy(8.dp)) {
    items(library) { sticker ->
     Row(Modifier.fillMaxWidth().background(Panel,RoundedCornerShape(12.dp)).padding(12.dp),verticalAlignment=Alignment.CenterVertically) {
      Column(Modifier.weight(1f)) { Text(sticker.pack,color=Gold,fontWeight=FontWeight.Bold); Text(sticker.uri.substringAfterLast('/'),color=Cream,fontSize=10.sp) }
      TextButton(onClick={library=library.filterNot{it==sticker};writePack(context,library)}) { Text("ဖယ်ရှား",color=Gold) }
     }
    }
   }
  }
  Text("Local storage • Animated stickers next milestone",color=Color.Gray,fontSize=10.sp,modifier=Modifier.padding(top=8.dp))
 }
}

private fun renderSticker(source:Bitmap, caption:String, outline:Int, square:Boolean):Bitmap {
 val output=Bitmap.createBitmap(512,512,Bitmap.Config.ARGB_8888)
 val canvas=android.graphics.Canvas(output)
 val scaled=if(square) {
  val side=minOf(source.width,source.height)
  val crop=Bitmap.createBitmap(source,(source.width-side)/2,(source.height-side)/2,side,side)
  Bitmap.createScaledBitmap(crop,512,512,true)
 } else Bitmap.createScaledBitmap(source,512,512,true)
 canvas.drawBitmap(scaled,0f,0f,Paint(Paint.ANTI_ALIAS_FLAG))
 if(caption.isNotBlank()) {
  val p=Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign=Paint.Align.CENTER;textSize=42f;typeface=Typeface.create(Typeface.DEFAULT,Typeface.BOLD);style=Paint.Style.STROKE;strokeWidth=outline.toFloat().coerceAtLeast(2f);color=android.graphics.Color.BLACK }
  canvas.drawText(caption,256f,468f,p);p.style=Paint.Style.FILL;p.color=android.graphics.Color.WHITE;canvas.drawText(caption,256f,468f,p)
 }
 return output
}
private fun exportPng(context:android.content.Context, bitmap:Bitmap):Uri? = runCatching {
 val values=ContentValues().apply {
  put(MediaStore.Images.Media.DISPLAY_NAME,"freepix_"+System.currentTimeMillis()+".png")
  put(MediaStore.Images.Media.MIME_TYPE,"image/png")
  if(Build.VERSION.SDK_INT>=29){put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/FREEPIX");put(MediaStore.Images.Media.IS_PENDING,1)}
 }
 val resolver=context.contentResolver
 val uri=resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values)?:return null
 val ok=resolver.openOutputStream(uri)?.use{bitmap.compress(Bitmap.CompressFormat.PNG,100,it)}?:false
 if(!ok){resolver.delete(uri,null,null);return null}
 if(Build.VERSION.SDK_INT>=29) resolver.update(uri,ContentValues().apply{put(MediaStore.Images.Media.IS_PENDING,0)},null,null)
 uri
}.getOrNull()
private fun readPack(context:android.content.Context):List<SavedSticker> = runCatching {
 val a=JSONArray(context.getSharedPreferences("freepix",0).getString("stickers","[]"))
 (0 until a.length()).map{val o=a.getJSONObject(it);SavedSticker(o.getString("pack"),o.getString("uri"))}
}.getOrDefault(emptyList())
private fun writePack(context:android.content.Context,items:List<SavedSticker>){
 val a=JSONArray();items.forEach{a.put(JSONObject().put("pack",it.pack).put("uri",it.uri))}
 context.getSharedPreferences("freepix",0).edit().putString("stickers",a.toString()).apply()
}
