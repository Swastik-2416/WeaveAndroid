package com.c3team21.weave

import android.Manifest
import android.content.Intent
import android.media.MediaRecorder
import android.net.Uri
import android.os.Build
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import org.json.*
import java.io.File

internal fun attachChatMedia(message:JSONObject,type:String):String {
    val file=when(type) {
        "audio/mp4" -> "voice.m4a"
        "video/mp4" -> "video.mp4"
        "video/quicktime" -> "video.mov"
        "application/pdf" -> "document.pdf"
        "image/jpeg" -> "image_0.jpg"
        else -> error("Unsupported attachment")
    }
    val path="conversations/"+message.field("conversation_id")+"/"+message.id+"/"+file
    if(type=="audio/mp4") message.put("audio_url",path)
    else message.put("image_urls",JSONArray(listOf(path)))
    return path
}

@Composable fun ChatAttachment(path:String,m:WeaveModel) {
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var preview by remember(path) {mutableStateOf<String?>(null)}
    val extension=path.substringBefore('?').substringAfterLast('.').lowercase()
    val pdf=extension=="pdf"
    val video=extension in listOf("mp4","mov","m4v","webm")
    val audio=extension in listOf("m4a","mp3","wav","aac","ogg")
    if(!video && !pdf && !audio) {
        val url by produceState<String?>(null,path) {value=runCatching {m.chatMedia(path)}.getOrNull()}
        if(url!=null) AsyncImage(url,"Photo",Modifier.fillMaxWidth().heightIn(max=240.dp))
    }
    TextButton({
        scope.launch {
            runCatching {
                val url=checkNotNull(m.chatMedia(path))
                if(pdf) context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(url)))
                else preview=url
            }.onFailure {m.error="Couldn’t open this attachment. Please retry."}
        }
    },colors=ButtonDefaults.textButtonColors(contentColor=LocalContentColor.current)) {
        Text(when {pdf->"Open PDF";video->"Play video";audio->"Play voice note";else->"View photo"})
    }
    preview?.let {url ->
        Dialog({preview=null}) {
            Surface(shape=rounded) {
                Column {
                    if(video || audio) AndroidView(factory={ctx ->
                        VideoView(ctx).apply {
                            setMediaController(MediaController(ctx).also {it.setAnchorView(this)})
                            setOnErrorListener {_,_,_ ->preview=null;m.error="Couldn’t play this attachment.";true}
                            setVideoURI(Uri.parse(url))
                            start()
                        }
                    },modifier=Modifier.fillMaxWidth().height(if(audio) 110.dp else 340.dp),
                        onRelease={it.stopPlayback()},update={})
                    else AsyncImage(url,"Photo",Modifier.fillMaxWidth().heightIn(max=480.dp))
                    TextButton({preview=null}) {Text(ui("Close"))}
                }
            }
        }
    }
}

@Suppress("DEPRECATION")
@Composable fun AttachButton(m:WeaveModel,enabled:Boolean,onRecording:(Boolean)->Unit,choose:(String,String)->Unit) {
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var menu by remember {mutableStateOf(false)}
    var recorder by remember {mutableStateOf<MediaRecorder?>(null)}
    var output by remember {mutableStateOf<File?>(null)}
    fun stop(keep:Boolean) {
        val active=recorder ?: return
        recorder=null
        onRecording(false)
        val ok=runCatching {active.stop()}.isSuccess
        active.release()
        output?.let {
            if(keep && ok) choose(Uri.fromFile(it).toString(),"audio/mp4")
            else it.delete()
        }
        if(keep && !ok) m.error="Voice note too short. Try again."
    }
    DisposableEffect(lifecycle) {
        val observer=LifecycleEventObserver {_,event ->if(event==Lifecycle.Event.ON_STOP) stop(false)}
        lifecycle.addObserver(observer)
        onDispose {lifecycle.removeObserver(observer);stop(false)}
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {ok ->
        if(!ok) m.error="Microphone access is needed to record voice notes."
        else runCatching {
            val file=File.createTempFile("voice-",".m4a",context.cacheDir)
            output=file
            val active=if(Build.VERSION.SDK_INT>=31) MediaRecorder(context) else MediaRecorder()
            recorder=active
            active.setAudioSource(MediaRecorder.AudioSource.MIC)
            active.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            active.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            active.setOutputFile(file)
            active.prepare()
            active.start()
            onRecording(true)
        }.onFailure {stop(false);m.error="Couldn’t start recording."}
    }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {uri ->
        if(uri!=null) {
            val type=context.contentResolver.getType(uri).orEmpty()
            when {
                type.startsWith("image/") -> choose(uri.toString(),"image/jpeg")
                type in listOf("application/pdf","video/mp4","video/quicktime") -> choose(uri.toString(),type)
                else -> m.error="Select a photo, MP4, MOV or PDF."
            }
        }
    }
    Box {
        if(recorder!=null) IconButton({stop(true)}) {Icon(Icons.Rounded.StopCircle,"Stop recording",tint=colors.error)}
        else IconButton({menu=true},enabled=enabled) {Icon(Icons.Rounded.AddCircleOutline,"Attach")}
        DropdownMenu(menu,{menu=false}) {
            DropdownMenuItem(text={Text("Photo or video")},onClick={menu=false;picker.launch(arrayOf("image/*","video/mp4","video/quicktime"))})
            DropdownMenuItem(text={Text(ui("PDF document"))},onClick={menu=false;picker.launch(arrayOf("application/pdf"))})
            DropdownMenuItem(text={Text("Record voice note")},onClick={menu=false;permission.launch(Manifest.permission.RECORD_AUDIO)})
        }
    }
}
