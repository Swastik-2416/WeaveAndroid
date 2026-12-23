package com.c3team21.weave

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.*
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.livekit.android.LiveKit
import io.livekit.android.events.RoomEvent
import io.livekit.android.room.track.DataPublishReliability
import io.livekit.android.room.track.RemoteTrackPublication
import kotlinx.coroutines.*
import org.json.JSONObject

@Composable fun AudioRoom(pod:JSONObject,m:WeaveModel,host:Boolean) {
    val context=LocalContext.current
    val lifecycle=LocalLifecycleOwner.current.lifecycle
    var retry by remember {mutableIntStateOf(0)}
    var connected by remember {mutableStateOf(false)}
    var mic by remember {mutableStateOf(false)}
    var speaker by remember {mutableStateOf(false)}
    var requested by remember {mutableStateOf(false)}
    var failed by remember {mutableStateOf(false)}
    val requests=remember {mutableStateListOf<String>()}
    var active by remember {mutableStateOf<io.livekit.android.room.Room?>(null)}
    val scope=rememberCoroutineScope()
    LaunchedEffect(pod.id,retry) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            failed=false
            val room=LiveKit.create(context.applicationContext)
            try {
                val token=m.voiceToken(pod.id)
                room.connect(token.getString("url"),token.getString("token"))
                active=room
                connected=true
                speaker=room.localParticipant.permissions?.canPublish==true
                room.events.events.collect {event ->
                    if(event is RoomEvent.Disconnected) {failed=true;connected=false;active=null}
                    if(host && event is RoomEvent.DataReceived && event.topic=="speak-request") {
                        val id=event.participant?.identity?.value
                        if(id!=null && !m.blocked(id) && id !in requests) requests.add(id)
                    }
                    room.remoteParticipants.forEach { (identity,person) ->
                        if(m.blocked(identity.value)) person.trackPublications.values.filterIsInstance<RemoteTrackPublication>()
                            .filter {it.subscribed}.forEach {it.setSubscribed(false)}
                    }
                    speaker=room.localParticipant.permissions?.canPublish==true
                    mic=room.localParticipant.isMicrophoneEnabled
                }
            } catch(e:CancellationException) {throw e}
            catch(e:Exception) {failed=true}
            finally {
                active=null
                connected=false
                mic=false
                requested=false
                requests.clear()
                room.disconnect()
                room.release()
            }
        }
    }
    fun microphone(enabled:Boolean) {
        val room=active ?: return
        scope.launch {
            runCatching {room.localParticipant.setMicrophoneEnabled(enabled)}
                .onFailure {m.error="Couldn’t change the microphone."}
            mic=room.localParticipant.isMicrophoneEnabled
        }
    }
    val permission=rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if(it) microphone(true) else m.error="Allow microphone access to speak."
    }
    Panel {
        Heading("On stage")
        when {
            failed -> TextButton({retry++}) {Text("Audio disconnected. Retry")}
            !connected -> Text("Connecting to audio…")
            speaker -> Button({if(mic) microphone(false) else permission.launch(Manifest.permission.RECORD_AUDIO)}) {
                Text(if(mic) "Mute microphone" else "Turn microphone on")
            }
            else -> Button({
                val room=active ?: return@Button
                scope.launch {
                    runCatching {
                        room.localParticipant.publishData(m.user.toByteArray(),DataPublishReliability.RELIABLE,"speak-request").getOrThrow()
                    }.onSuccess {requested=true}.onFailure {m.error="Couldn’t request to speak."}
                }
            },enabled=!requested) { Text(if(requested) "Hand raised · waiting" else "Request to speak") }
        }
        if(host) requests.toList().forEach {id ->
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text(m.name(id),Modifier.weight(1f))
                TextButton({m.podAction(pod,"promote",id) {requests.remove(id)}},enabled=!m.busy) {Text("Allow")}
                TextButton({requests.remove(id)}) {Text("Decline")}
            }
        }
    }
}
