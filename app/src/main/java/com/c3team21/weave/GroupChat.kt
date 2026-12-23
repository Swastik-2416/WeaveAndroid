package com.c3team21.weave

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import org.json.*
import java.util.UUID
import java.time.Instant

internal fun newGroupChat(group:JSONObject,user:String)=JSONObject()
    .put("id",UUID.randomUUID().toString()).put("group_name",group.field("name")+" Chat")
    .put("is_group",true).put("participant_ids",JSONArray(listOf(user)))
    .put("last_message","").put("last_message_at",Instant.now().toString())

internal fun participantsWith(chat:JSONObject,user:String)=(chat.strings("participant_ids")+user).distinct()

internal fun chatMessage(chat:JSONObject,user:String,text:String):JSONObject {
    check(user.isNotBlank() && user in chat.strings("participant_ids"))
    // Older chat schemas require a receiver even for groups. Only the conversation routes group messages.
    val recipient=if(chat.optBoolean("is_group")) user else chat.other(user)
    check(recipient.isNotEmpty()) {"This conversation is unavailable."}
    return JSONObject().put("id",UUID.randomUUID().toString()).put("conversation_id",chat.id)
        .put("sender_id",user).put("receiver_id",recipient).put("content",text.trim())
        .put("created_at",Instant.now().toString()).put("is_read",false)
}

@Composable fun ChatScreen(chat:JSONObject,m:WeaveModel,modifier:Modifier) {
    var draft by rememberSaveable {mutableStateOf("")}
    var photo by rememberSaveable {mutableStateOf<String?>(null)}
    var type by rememberSaveable {mutableStateOf("image/jpeg")}
    var recording by remember {mutableStateOf(false)}
    var limit by remember {mutableIntStateOf(100)}
    var more by remember {mutableStateOf(false)}
    fun clearAttachment() {
        if(type=="audio/mp4") photo?.let {java.io.File(java.net.URI(it)).delete()}
        photo=null
    }
    var messages by remember(chat.id) {mutableStateOf(emptyList<JSONObject>())}
    var issue by remember {mutableStateOf(false)}
    var loading by remember {mutableStateOf(true)}
    var revision by remember {mutableIntStateOf(0)}
    val list=rememberLazyListState()
    LaunchedEffect(chat.id,revision,limit) {
        while(true) {
            runCatching {m.chatHistory(chat.id,limit)}.onSuccess {(rows,hasMore) ->
                messages=rows
                more=hasMore
                issue=false
            }.onFailure {issue=true}
            loading=false
            delay(4000)
        }
    }
    LaunchedEffect(messages.firstOrNull()?.id) {if(messages.isNotEmpty() && list.firstVisibleItemIndex==0) list.scrollToItem(0)}
    Column(modifier.fillMaxSize().imePadding()) {
        if(issue) TextButton({revision++}) {Text("Couldn’t refresh messages. Retry")}
        if(loading) LinearProgressIndicator(Modifier.fillMaxWidth())
        if(!loading && !issue && messages.isEmpty()) Text("Start the conversation",Modifier.padding(20.dp),color=colors.onSurfaceVariant)
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,reverseLayout=true,contentPadding=PaddingValues(14.dp),
            verticalArrangement=Arrangement.spacedBy(8.dp,Alignment.Bottom)) {
            items(messages,key={it.id}) { entry ->
                val sender=entry.field("sender_id")
                val mine=sender==m.user
                Row(Modifier.fillMaxWidth(),horizontalArrangement=if(mine) Arrangement.End else Arrangement.Start) {
                    Surface(shape=RoundedCornerShape(18.dp),color=if(mine) colors.primary else colors.surface,
                        contentColor=if(mine) colors.onPrimary else colors.onSurface) {
                        Column(Modifier.widthIn(max=290.dp).padding(horizontal=14.dp,vertical=8.dp)) {
                            if(!mine && chat.optBoolean("is_group")) Text(m.name(sender),fontWeight=FontWeight.Bold,color=colors.primary)
                            entry.strings("image_urls").forEach {path -> ChatAttachment(path,m)}
                            if(entry.field("content").isNotEmpty()) Text(entry.field("content"))
                            if(entry.field("audio_url").isNotEmpty()) ChatAttachment(entry.field("audio_url"),m)
                            Row(Modifier.align(Alignment.End),verticalAlignment=Alignment.CenterVertically) {
                                Text(entry.field("created_at").instant()?.formatTime("h:mm a").orEmpty(),fontSize=11.sp)
                                ChatActions(entry,m,mine) {revision++}
                            }
                        }
                    }
                }
            }
            if(more) item {TextButton({limit+=100}) {Text("Load earlier messages")}}
        }
        if(recording) Text("Recording… Tap Stop to attach.",Modifier.padding(10.dp),color=colors.error)
        photo?.let {
            Row(verticalAlignment=Alignment.CenterVertically) {
                if(type=="image/jpeg") AsyncImage(it,"Attached photo",Modifier.size(76.dp))
                else Text(when(type) {"application/pdf"->"PDF document";"audio/mp4"->"Voice note";else->"Video"},Modifier.padding(12.dp))
                IconButton({clearAttachment()},enabled=!m.busy) {Icon(Icons.Rounded.Close,"Remove attachment")}
            }
        }
        Row(Modifier.fillMaxWidth().padding(8.dp),verticalAlignment=Alignment.CenterVertically) {
            AttachButton(m,!m.busy && photo==null,{recording=it}) {uri,mime->photo=uri;type=mime}
            OutlinedTextField(draft,{if(it.codePointCount(0,it.length)<=4000) draft=it},Modifier.weight(1f),
                shape=rounded,placeholder={Text("Message")},maxLines=5,readOnly=m.busy)
            FilledIconButton({m.sendChat(chat,draft,photo,type) {draft="";clearAttachment();revision++}},
                enabled=!recording && !m.busy && (draft.isNotBlank() || photo!=null)) {Icon(Icons.AutoMirrored.Rounded.Send,"Send")}
        }
    }
}

@Composable private fun ChatActions(row:JSONObject,m:WeaveModel,mine:Boolean,refresh:()->Unit) {
    var menu by remember {mutableStateOf(false)}
    var confirm by remember {mutableStateOf(false)}
    Box {
        IconButton({menu=true},Modifier.size(36.dp)) {Icon(Icons.Rounded.MoreHoriz,"Message options",Modifier.size(18.dp))}
        DropdownMenu(menu,{menu=false}) {
            if(mine) DropdownMenuItem(text={Text("Delete message")},onClick={menu=false;confirm=true})
            else {
                DropdownMenuItem(text={Text("Report message")},onClick={menu=false;m.report("message",row.id,"other")})
                DropdownMenuItem(text={Text("Block sender")},onClick={menu=false;confirm=true})
            }
        }
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text(if(mine) "Delete this message?" else "Block this sender?")},
        dismissButton={TextButton({confirm=false}) {Text("Cancel")}},confirmButton={TextButton({
            confirm=false
            if(mine) m.change("messages",mapOf("id" to row.id,"sender_id" to m.user),true,refresh)
            else m.change("blocked_users",mapOf("blocker_id" to m.user,"blocked_id" to row.field("sender_id")))
        },enabled=!m.busy) {Text("Confirm")}})
}
