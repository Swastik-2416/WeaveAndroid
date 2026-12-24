package com.c3team21.weave

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.time.Instant

internal fun draftTargets(groups:List<JSONObject>,events:List<TownEvent>,keys:Set<String?>):Map<String?,Page> {
    val joined=groups.associateBy { it.id }
    return buildMap {
        for(key in keys) {
            when {
                key==null -> put(null,Page("New post"))
                key in joined -> put(key,Page("New post",row=joined[key]))
                key.startsWith("event-") -> {
                    val event=events.firstOrNull { key.startsWith("event-${it.id}-") } ?: continue
                    val group=key.removePrefix("event-${event.id}-")
                    if(group.isNotEmpty() && group !in joined) continue
                    if(!event.public && (group.isEmpty() || group!=event.row.field("community_id"))) continue
                    put(key,Page("New post",row=joined[group],shared=event))
                }
            }
        }
    }
}

@Composable internal fun MemberMenu(id:String,m:WeaveModel) {
    var menu by remember { mutableStateOf(false) }
    var block by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf(false) }
    Box {
        IconButton({menu=true}) { Icon(Icons.Rounded.MoreHoriz,"More options") }
        DropdownMenu(menu,{menu=false}) {
            DropdownMenuItem(text={Text(ui("Block"))},onClick={menu=false;m.account("block this account") {block=true}})
            DropdownMenuItem(text={Text(ui("Report"))},onClick={menu=false;m.account("report this account") {report=true}})
        }
    }
    if(block) AlertDialog(onDismissRequest={block=false},title={Text("Block ${m.name(id)}?")},
        text={Text("Their posts, comments, events and messages will be hidden. You can unblock them in Settings.")},
        confirmButton={TextButton({
            block=false
            m.change("blocked_users",mapOf("blocker_id" to m.user,"blocked_id" to id))
        },enabled=!m.busy) { Text(ui("Block"),color=colors.error) }},
        dismissButton={TextButton({block=false}) {Text(ui("Cancel"))}})
    if(report) ReportDialog("user",id,m) { report=false }
}

data class ProfileContent(val posts:List<JSONObject>,val followers:List<String>,val following:List<String>)

internal fun connectionIds(edges:List<JSONObject>,id:String,outgoing:Boolean,blocked:Set<String>):List<String> {
    val from=if(outgoing) "follower_id" else "following_id"
    val to=if(outgoing) "following_id" else "follower_id"
    return edges.filter { it.field(from)==id }.map { it.field(to) }
        .filter { it.isNotBlank() && it!=id && it !in blocked }.distinct()
}

internal fun pastEvents(events:List<TownEvent>,user:String,joined:Set<String>,created:Boolean,now:Instant)=
    events.filter {
        if(created) it.date<now && user in listOf(it.row.field("created_by"),it.row.field("organizer_id"))
        else it.id in joined && it.start?.isBefore(now)==true
    }.sortedByDescending { it.start }

@Composable private fun FollowButton(id:String,m:WeaveModel) {
    val following=m.has("following","following_id",id)
    OutlinedButton({m.account("follow this member") {
        m.change("Follow",mapOf("follower_id" to m.user,"following_id" to id),following)
    }},enabled=!m.busy) { Text(ui(if(following) "Unfollow" else "Follow")) }
}

@Composable fun Profile(page:Page,m:WeaveModel,modifier:Modifier) {
    val id=page.row?.id ?: m.user
    val mine=id==m.user
    val nav=m.navigator
    val person=m["people"].find { it.id==id } ?: page.row
    val suggested=page.title=="People you may know"
    var search by rememberSaveable { mutableStateOf("") }
    var suggestions by remember { mutableStateOf(emptyMap<String,String>()) }
    var savedPosts by remember { mutableStateOf(emptyList<JSONObject>()) }
    var loading by remember { mutableStateOf(false) }
    val connections=suggested || page.title in listOf("Followers","Following")
    var content by remember(id) { mutableStateOf<ProfileContent?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var selected by rememberSaveable(id) { mutableIntStateOf(if(page.title=="Following") 1 else 0) }
    val blocked=m.blocked(id)
    LaunchedEffect(id,m.data,retry,blocked,selected) {
        if(blocked || id.isBlank()) return@LaunchedEffect
        failed=false
        loading=true
        try {
            if(!suggested) content=m.profileContent(id) else content=ProfileContent(emptyList(),emptyList(),emptyList())
            if(suggested) suggestions=m.suggestedProfiles()
            if(!connections && mine && selected==1) savedPosts=m.bookmarkedPosts()
        }
        catch(e:CancellationException) { throw e }
        catch(e:Exception) { failed=true }
        finally { loading=false }
    }
    val info=content
    LazyColumn(modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)) {
        if(blocked) {
            item {
                Text("You blocked this account.")
                TextButton({m.change("blocked_users",mapOf("blocker_id" to m.user,"blocked_id" to id),true)},enabled=!m.busy) { Text(ui("Unblock")) }
            }
            return@LazyColumn
        }
        if(!connections) item { ProfileHeader(person,id,info,m) { selected=0 } }
        if(failed) item { TextButton({retry++}) { Text("Couldn’t load profile. Retry") } }
        if(info==null) {
            if(!failed) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            return@LazyColumn
        }
        if(connections) {
            if(!suggested) item { Sections(listOf("Followers","Following"),selected) { selected=it } }
            item { OutlinedTextField(search,{search=it},Modifier.fillMaxWidth(),singleLine=true,
                leadingIcon={Icon(Icons.Rounded.Search,null)},label={Text(ui("Search by name or username"))}) }
            val ids=if(suggested) suggestions.keys.toList() else if(selected==0) info.followers else info.following
            val query=search.trim().removePrefix("@")
            val people=m["people"].associateBy { it.id }
            val matches=ids.filter { other ->
                val who=people[other]
                who!=null && (who.field("name").contains(query,true) || who.field("username").contains(query,true))
            }
            if(mine && !suggested) item { TextButton({nav.open("People you may know",person)}) { Text(ui("People you may know")) } }
            if(matches.isEmpty() && !failed && !loading) item {
                Text(when {
                    search.isNotBlank() -> "No matches"
                    suggested -> "No suggestions yet."
                    selected==0 -> "No followers yet."
                    else -> "No accounts followed yet."
                })
            }
            items(matches,key={it}) { other ->
                val who=people.getValue(other)
                ListItem(headlineContent={Text(m.name(other))},leadingContent={Avatar(who,m.name(other),44.dp)},
                    supportingContent={Text(suggestions[other] ?: ("@"+who.field("username").removePrefix("@")))},
                    trailingContent={if(other!=m.user) FollowButton(other,m)},
                    modifier=Modifier.clickable { nav.open("Author",who) })
            }
            return@LazyColumn
        }
        if(mine) item { Sections(listOf("Posts","Saved","Drafts"),selected) { selected=it } }
        if(mine && selected==2) {
            val drafts=m.profileDrafts()
            if(drafts.isEmpty()) item { Text("Unpublished posts you save on this device will appear here.") }
            items(drafts.entries.toList().chunked(3)) { row ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    row.forEach { (key,target) ->
                        Surface(onClick={nav.stack.add(target)},modifier=Modifier.weight(1f).aspectRatio(1f),
                            shape=MaterialTheme.shapes.medium) {
                            Box {
                                val image=m.draftMedia(key).firstOrNull()
                                if(image!=null) AsyncImage(image,"Photo draft",Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                                else Text(m.draft(key),Modifier.padding(8.dp),maxLines=3,overflow=TextOverflow.Ellipsis,
                                    style=MaterialTheme.typography.bodySmall)
                                Text(target.shared?.title ?: target.row?.field("name") ?: "Buzz",
                                    Modifier.align(Alignment.BottomStart).fillMaxWidth().background(colors.surface.copy(.88f)).padding(6.dp),
                                    style=MaterialTheme.typography.labelSmall,maxLines=1,overflow=TextOverflow.Ellipsis)
                            }
                        }
                    }
                    repeat(3-row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        } else {
            val saved=mine && selected==1
            if(saved) item { OutlinedButton({nav.open("Saved stories")},Modifier.fillMaxWidth()) { Text(ui("Saved stories")) } }
            val posts=if(saved) savedPosts else info.posts
            if(posts.isEmpty() && !loading && !failed) item {
                Column(Modifier.fillMaxWidth().padding(vertical=24.dp),horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text(ui(if(saved) "No bookmarked posts yet." else "No posts yet."),color=colors.onSurfaceVariant)
                    if(mine && !saved) Button({nav.open("New post")}) { Text(ui("Create your first post")) }
                }
            }
            items(posts,key={it.id}) { BuzzCard(it,m,hideAuthor=!saved) }
        }
    }
}

@Composable private fun ProfileHeader(person:JSONObject?,id:String,info:ProfileContent?,m:WeaveModel,selectPosts:()->Unit) {
    val mine=id==m.user
    val name=person?.field("name").orEmpty().ifBlank { m.name(id) }
    val source=person?.field("profile_picture")?.takeIf { it.startsWith("https://") }
    val owner=m["viewer"].singleOrNull { it.id==id }
    var preview by remember { mutableStateOf(false) }
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if(uri!=null && owner!=null) m.saveProfile(null,owner,ProfileEdit.from(owner),uri.toString())
    }
    val gold=Color(0xffe6b141)
    val accent=colors.primary
    Column(verticalArrangement=Arrangement.spacedBy(16.dp)) {
        Box {
            Rangoli(Modifier.size(142.dp).align(Alignment.TopEnd).alpha(.09f),animated=false)
            Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(18.dp)) {
                Box(Modifier.rotate(-4f)) {
                    Surface(shape=RoundedCornerShape(8.dp),shadowElevation=4.dp) {
                        Box(Modifier.padding(7.dp).padding(bottom=15.dp).size(88.dp).clip(RoundedCornerShape(5.dp))
                            .background(colors.surfaceVariant).clickable(enabled=source!=null) {preview=true},contentAlignment=Alignment.Center) {
                            Text(name.take(1).uppercase(),style=MaterialTheme.typography.headlineLarge,color=accent)
                            if(source!=null) AsyncImage(source,"Profile photo",Modifier.fillMaxSize(),contentScale=ContentScale.Crop)
                        }
                    }
                    Box(Modifier.offset(x=6.dp,y=(-5).dp).rotate(-20f).size(50.dp,15.dp).background(gold.copy(.5f)))
                    if(mine) FilledIconButton({picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))},
                        Modifier.align(Alignment.BottomEnd).offset(x=8.dp,y=8.dp),enabled=!m.busy && owner!=null) {
                        Icon(Icons.Rounded.PhotoCamera,"Change profile photo",Modifier.size(18.dp))
                    }
                }
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Text(name,Modifier.drawBehind {
                        drawRect(gold.copy(.3f),topLeft=Offset(0f,size.height-10.dp.toPx()),size=Size(size.width,10.dp.toPx()))
                    },style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.Bold)
                    person?.field("username")?.takeIf {it.isNotBlank()}?.let {
                        Text("@"+it.removePrefix("@"),style=MaterialTheme.typography.bodyMedium,color=colors.onSurfaceVariant)
                    }
                    if(mine) TextButton({m.navigator.open("Edit profile")},contentPadding=PaddingValues(horizontal=0.dp)) {
                        Text(ui("Edit profile"))
                    }
                }
            }
        }
        person?.field("bio")?.takeIf { it.isNotBlank() }?.let { bio ->
            Text(bio,Modifier.fillMaxWidth().drawBehind {
                drawRect(accent.copy(.55f),size=Size(3.dp.toPx(),size.height))
            }.padding(start=12.dp),style=MaterialTheme.typography.bodyLarge,fontStyle=FontStyle.Italic)
        }
        if(info!=null) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            listOf("Followers" to info.followers.size,"Following" to info.following.size,"Posts" to info.posts.size)
                .forEachIndexed { index,(label,count) ->
                    Surface(onClick={
                        if(label=="Posts") selectPosts() else if(person!=null) m.navigator.open(label,person)
                    },modifier=Modifier.weight(1f).rotate(listOf(-4f,2.5f,-1.5f)[index]),shape=RoundedCornerShape(10.dp),
                        shadowElevation=1.dp,border=BorderStroke(1.dp,colors.surfaceVariant)) {
                        Column(Modifier.padding(vertical=10.dp,horizontal=3.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                            Text(count.toString(),style=MaterialTheme.typography.titleLarge)
                            Text(ui(label),style=MaterialTheme.typography.labelMedium,color=colors.onSurfaceVariant)
                        }
                    }
                }
        }
        if(!mine) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp,Alignment.CenterHorizontally)) {
            FollowButton(id,m)
            Button({m.account("message this member") {m.contactHost(id)}},enabled=!m.busy) {Text(ui("Message"))}
        }
    }
    if(preview && source!=null) Dialog(onDismissRequest={preview=false},properties=DialogProperties(usePlatformDefaultWidth=false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            AsyncImage(source,"Profile photo",Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
            IconButton({preview=false},Modifier.align(Alignment.TopEnd).statusBarsPadding()) {
                Icon(Icons.Rounded.Close,"Close",tint=Color.White)
            }
        }
    }
}
