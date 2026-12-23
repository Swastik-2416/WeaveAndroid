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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import java.time.ZoneId
import java.time.LocalDate
import java.time.Duration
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
            verticalArrangement=Arrangement.spacedBy(3.dp,Alignment.Bottom)) {
            itemsIndexed(messages,key={_,entry->entry.id}) {i,entry ->
                val older=messages.getOrNull(i+1)
                val newer=messages.getOrNull(i-1)
                val first=!sameRun(entry,older)
                val last=!sameRun(entry,newer)
                val time=entry.field("created_at").instant()
                val day=time?.atZone(ZoneId.systemDefault())?.toLocalDate()
                Column {
                    if(day!=null && day!=older?.field("created_at")?.instant()?.atZone(ZoneId.systemDefault())?.toLocalDate()) {
                        val label=when(day) {
                            LocalDate.now()->"Today"
                            LocalDate.now().minusDays(1)->"Yesterday"
                            else->time.formatTime("EEE, d MMM yyyy")
                        }
                        Box(Modifier.fillMaxWidth().padding(vertical=12.dp),contentAlignment=Alignment.Center) {
                            Text(label,style=MaterialTheme.typography.labelMedium,color=colors.onSurfaceVariant)
                        }
                    }
                    Bubble(entry,m,chat.optBoolean("is_group"),first,last) {revision++}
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
        HorizontalDivider(color=colors.outlineVariant)
        Row(Modifier.fillMaxWidth().background(colors.surface).padding(horizontal=4.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically) {
            AttachButton(m,!m.busy && photo==null,{recording=it}) {uri,mime->photo=uri;type=mime}
            TextField(draft,{if(it.codePointCount(0,it.length)<=4000) draft=it},Modifier.weight(1f),
                shape=MaterialTheme.shapes.extraLarge,
                colors=TextFieldDefaults.colors(focusedIndicatorColor=androidx.compose.ui.graphics.Color.Transparent,
                    unfocusedIndicatorColor=androidx.compose.ui.graphics.Color.Transparent,
                    focusedContainerColor=colors.surfaceVariant,unfocusedContainerColor=colors.surfaceVariant),
                placeholder={Text(ui("Message"))},maxLines=5,readOnly=m.busy)
            FilledIconButton({m.sendChat(chat,draft,photo,type) {draft="";clearAttachment();revision++}},
                enabled=!recording && !m.busy && (draft.isNotBlank() || photo!=null)) {Icon(Icons.AutoMirrored.Rounded.Send,"Send")}
        }
    }
}

internal fun sameRun(row:JSONObject,other:JSONObject?,zone:ZoneId=ZoneId.systemDefault()):Boolean {
    if(other==null || row.field("sender_id")!=other.field("sender_id")) return false
    val a=row.field("created_at").instant()?.atZone(zone) ?: return false
    val b=other.field("created_at").instant()?.atZone(zone) ?: return false
    return a.toLocalDate()==b.toLocalDate() && Duration.between(a,b).abs()<Duration.ofMinutes(5)
}

@Composable private fun Bubble(row:JSONObject,m:WeaveModel,group:Boolean,first:Boolean,last:Boolean,refresh:()->Unit) {
    val sender=row.field("sender_id")
    val mine=sender==m.user
    val text=row.field("content")
    val context=LocalContext.current
    var menu by remember {mutableStateOf(false)}
    var confirm by remember {mutableStateOf(false)}
    val edge=if(last) 18.dp else 5.dp
    val start=if(first) 18.dp else 5.dp
    val shape=if(mine) RoundedCornerShape(18.dp,start,edge,18.dp) else RoundedCornerShape(start,18.dp,18.dp,edge)
    Row(Modifier.fillMaxWidth().padding(top=if(first) 8.dp else 0.dp),
        horizontalArrangement=if(mine) Arrangement.End else Arrangement.Start) {
        if(group && !mine) Box(Modifier.width(42.dp)) {
            if(first) Avatar(m["people"].find {it.id==sender},m.name(sender),34.dp)
        }
        Column(Modifier.fillMaxWidth(if(mine) .79f else .88f),
            horizontalAlignment=if(mine) Alignment.End else Alignment.Start) {
            if(group && !mine && first) Text(m.name(sender),Modifier.padding(start=4.dp,bottom=4.dp),
                style=MaterialTheme.typography.labelLarge,color=colors.primary)
            Surface(shape=shape,color=if(mine) colors.primary else colors.surface,
                contentColor=if(mine) colors.onPrimary else colors.onSurface) {
                Column(Modifier.combinedClickable(onClick={menu=true},onLongClickLabel="Message options",onLongClick={menu=true})
                    .padding(horizontal=14.dp,vertical=10.dp)) {
                    row.strings("image_urls").forEach {ChatAttachment(it,m)}
                    if(text.isNotBlank()) Text(text,style=MaterialTheme.typography.bodyLarge)
                    if(row.field("audio_url").isNotEmpty()) ChatAttachment(row.field("audio_url"),m)
                }
            }
            if(last) Text(row.field("created_at").instant()?.formatTime("h:mm a").orEmpty(),
                Modifier.padding(horizontal=4.dp,vertical=3.dp),style=MaterialTheme.typography.labelSmall,color=colors.onSurfaceVariant)
        }
        DropdownMenu(menu,{menu=false}) {
            if(text.isNotBlank()) DropdownMenuItem(text={Text("Copy")},onClick={
                menu=false
                context.getSystemService(android.content.ClipboardManager::class.java)
                    .setPrimaryClip(android.content.ClipData.newPlainText("Message",text))
            })
            if(mine) DropdownMenuItem(text={Text("Delete message")},onClick={menu=false;confirm=true})
            else {
                DropdownMenuItem(text={Text(ui("Report message"))},onClick={menu=false;m.report("message",row.id,"other")})
                DropdownMenuItem(text={Text("Block sender")},onClick={menu=false;confirm=true})
            }
        }
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text(if(mine) "Delete this message?" else "Block this sender?")},
        dismissButton={TextButton({confirm=false}) {Text(ui("Cancel"))}},confirmButton={TextButton({
            confirm=false
            if(mine) m.change("messages",mapOf("id" to row.id,"sender_id" to m.user),true,refresh)
            else m.change("blocked_users",mapOf("blocker_id" to m.user,"blocked_id" to row.field("sender_id")))
        },enabled=!m.busy) {Text(ui("Confirm"))}})
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable fun ChatHeader(chat:JSONObject,m:WeaveModel) {
    val group=chat.optBoolean("is_group")
    val title=if(group) chat.field("group_name").removeSuffix(" Chat") else m.name(chat.other(m.user))
    val members=chat.strings("participant_ids").size
    TopAppBar(title={
        Column(Modifier.clickable(enabled=group) {m.navigator.open("Chat members",chat)}) {
            Text(title,style=MaterialTheme.typography.titleMedium,maxLines=1,overflow=TextOverflow.Ellipsis)
            if(group) Text(if(members==1) "1 member" else "$members members",
                style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
        }
    },windowInsets=WindowInsets(0),navigationIcon={
        IconButton({m.navigator.back()}) {Icon(Icons.AutoMirrored.Rounded.ArrowBack,"Back")}
    },actions={
        if(group) IconButton({m.navigator.open("Chat members",chat)}) {Icon(Icons.Rounded.Group,"Chat members")}
    },colors=TopAppBarDefaults.topAppBarColors(containerColor=colors.surface))
}
