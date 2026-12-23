package com.c3team21.weave

import android.app.Application
import android.graphics.*
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.*
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import kotlinx.coroutines.*
import java.io.ByteArrayOutputStream

// Re-encode before upload so the original EXIF location is never shared.
internal suspend fun preparePhoto(app:Application,value:String)=withContext(Dispatchers.IO) {
    val uri=Uri.parse(value)
    val resolver=app.contentResolver
    val photo=try {
        if(Build.VERSION.SDK_INT>=28) {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver,uri)) { decoder,info,_ ->
                val longest=maxOf(info.size.width,info.size.height)
                decoder.allocator=ImageDecoder.ALLOCATOR_SOFTWARE
                if(longest>1920) decoder.setTargetSize(
                    (info.size.width*1920/longest).coerceAtLeast(1),
                    (info.size.height*1920/longest).coerceAtLeast(1))
            }
        } else {
            val opts=BitmapFactory.Options().apply { inJustDecodeBounds=true }
            resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it,null,opts) }
            opts.inJustDecodeBounds=false
            while(maxOf(opts.outWidth,opts.outHeight)/opts.inSampleSize>1920) opts.inSampleSize*=2
            resolver.openInputStream(uri).use { BitmapFactory.decodeStream(it,null,opts) }
        }
    } catch(e:Exception) { null } ?: error("Photo unavailable. Remove it and choose it again.")
    try {
        ByteArrayOutputStream().use {
            check(photo.compress(Bitmap.CompressFormat.JPEG,87,it)) { "Couldn’t prepare photo." }
            it.toByteArray()
        }
    } finally { photo.recycle() }
}

@Composable fun PostComposer(m:WeaveModel,page:Page,modifier:Modifier) {
    val group=page.row?.id
    val shared=page.shared
    val key=shared?.let { "event-${it.id}-${group.orEmpty()}" } ?: group
    val context=LocalContext.current
    var text by rememberSaveable(m.user,group) { mutableStateOf(m.draft(key).ifBlank { shared?.let { "📅 ${it.title} · ${it.start?.formatTime("d MMM · h:mm a") ?: "TBD"} · ${it.address}" }.orEmpty() }) }
    var images by rememberSaveable(m.user,group) { mutableStateOf(ArrayList(m.draftMedia(key))) }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(10)) { selection ->
        val chosen=(images+selection.map { it.toString() }).distinct()
        if(chosen.size>10) m.error="You can attach up to 10 photos."
        images=ArrayList(chosen.take(10))
    }
    val count=text.codePointCount(0,text.length)
    val ready=text.isNotBlank() || images.isNotEmpty()
    val person=m["people"].find { it.id==m.user }
    fun save() {
        images.forEach { runCatching {
            context.contentResolver.takePersistableUriPermission(Uri.parse(it),Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } }
        m.saveDraft(key,text,images)
    }
    BackHandler { if(!m.busy) { save(); m.navigator.back() } }
    Column(modifier.fillMaxSize().imePadding().padding(horizontal=16.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            if(person!=null) Box(Modifier.weight(1f)) { Author(person,false,m) }
            else Spacer(Modifier.weight(1f))
            Button({m.publish(text,images,group,shared?.id,key) {
                if(m.navigator.stack.last()===page) m.navigator.back()
            }},enabled=!m.busy && ready) { Text(ui("Post")) }
        }
        page.row?.let { Text("Posting in "+it.field("name"),color=colors.primary) }
        TextField(text,{if(it.codePointCount(0,it.length)<=5000) text=it},
            Modifier.fillMaxWidth().weight(1f),readOnly=m.busy,
            placeholder={Text("Write a caption or add #tags…")},shape=RoundedCornerShape(18.dp),
            colors=TextFieldDefaults.colors(focusedContainerColor=colors.surface,unfocusedContainerColor=colors.surface,
                focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent))
        if(images.isNotEmpty()) LazyRow(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            items(images,key={it}) { uri ->
                Box {
                    AsyncImage(Uri.parse(uri),"Attached photo",Modifier.size(92.dp).clip(RoundedCornerShape(14.dp)),contentScale=ContentScale.Crop)
                    IconButton({images=ArrayList(images-uri)},Modifier.align(Alignment.TopEnd),enabled=!m.busy) {
                        Icon(Icons.Rounded.Cancel,"Remove photo",tint=Color.White,modifier=Modifier.background(Color.Black.copy(.6f),CircleShape))
                    }
                }
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically,modifier=Modifier.padding(bottom=6.dp)) {
            IconButton({picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},
                enabled=images.size<10 && !m.busy) { Icon(Icons.Rounded.AddPhotoAlternate,"Add photos",tint=colors.primary) }
            TextButton({save(); m.navigator.back()},enabled=!m.busy) { Text("Save draft") }
            Spacer(Modifier.weight(1f))
            Text("$count / 5000",color=colors.onSurfaceVariant,fontSize=12.sp)
        }
    }
}
