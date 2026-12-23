package com.c3team21.weave

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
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
    }},enabled=!m.busy) { Text(if(following) "Unfollow" else "Follow") }
}

@Composable fun Profile(page:Page,m:WeaveModel,modifier:Modifier) {
    val id=page.row?.id ?: m.user
    val mine=id==m.user
    val nav=m.navigator
    val person=m["people"].find { it.id==id } ?: page.row
    val connections=page.title in listOf("Followers","Following")
    var content by remember(id) { mutableStateOf<ProfileContent?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    var selected by rememberSaveable(id) { mutableIntStateOf(if(page.title=="Following") 1 else 0) }
    val blocked=m.blocked(id)
    LaunchedEffect(id,m.data,retry,blocked) {
        if(blocked || id.isBlank()) return@LaunchedEffect
        failed=false
        try { content=m.profileContent(id) }
        catch(e:CancellationException) { throw e }
        catch(e:Exception) { failed=true }
    }
    val info=content
    LazyColumn(modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)) {
        if(blocked) {
            item { Text("You blocked this account.") }
            return@LazyColumn
        }
        if(!connections) item {
            Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,
                verticalArrangement=Arrangement.spacedBy(6.dp)) {
                Avatar(person,m.name(id),88.dp)
                Text(m.name(id),style=MaterialTheme.typography.headlineSmall)
                person?.field("username")?.takeIf { it.isNotBlank() }?.let { Text("@"+it.removePrefix("@"),color=colors.onSurfaceVariant) }
                person?.field("bio")?.takeIf { it.isNotBlank() }?.let { Text(it,style=MaterialTheme.typography.bodyMedium) }
                if(mine) OutlinedButton({nav.open("Edit profile")}) { Text("Edit profile") }
                else Row(horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    FollowButton(id,m)
                    Button({m.account("message this member") { m.contactHost(id) }},enabled=!m.busy) { Text("Message") }
                }
                if(info!=null) Row(Modifier.fillMaxWidth()) {
                    listOf("Followers" to info.followers.size,"Following" to info.following.size,"Posts" to info.posts.size)
                        .forEach { (label,count) ->
                            Column(Modifier.weight(1f).clickable {
                                if(label=="Posts") selected=0 else if(person!=null) nav.open(label,person)
                            }.padding(vertical=10.dp),horizontalAlignment=Alignment.CenterHorizontally) {
                                Text(count.toString(),style=MaterialTheme.typography.titleLarge)
                                Text(label,style=MaterialTheme.typography.labelLarge,color=colors.onSurfaceVariant)
                            }
                        }
                }
            }
        }
        if(failed) item { TextButton({retry++}) { Text("Couldn’t load profile. Retry") } }
        if(info==null) {
            if(!failed) item { LinearProgressIndicator(Modifier.fillMaxWidth()) }
            return@LazyColumn
        }
        if(connections) {
            item { Sections(listOf("Followers","Following"),selected) { selected=it } }
            val ids=if(selected==0) info.followers else info.following
            if(ids.isEmpty()) item { Text(if(selected==0) "No followers yet." else "No accounts followed yet.") }
            items(ids,key={it}) { other ->
                val who=m["people"].find { it.id==other }
                ListItem(headlineContent={Text(m.name(other))},leadingContent={Avatar(who,m.name(other),44.dp)},
                    trailingContent={if(other!=m.user) FollowButton(other,m)},
                    modifier=Modifier.clickable(enabled=who!=null) { nav.open("Author",who) })
            }
            return@LazyColumn
        }
        if(mine) item { Sections(listOf("Posts","Saved","Drafts"),selected) { selected=it } }
        if(mine && selected==2) {
            val drafts=(listOf<JSONObject?>(null)+m["Community"].filter(m::joined)).filter {
                m.draft(it?.id).isNotBlank() || m.draftMedia(it?.id).isNotEmpty()
            }
            if(drafts.isEmpty()) item { Text("Unpublished posts you save on this device will appear here.") }
            items(drafts) { group ->
                ListItem(headlineContent={Text(group?.field("name") ?: "Buzz")},
                    supportingContent={Text(m.draft(group?.id).ifBlank { "Photo draft" },maxLines=2,overflow=TextOverflow.Ellipsis)},
                    modifier=Modifier.clickable { nav.open("New post",group) })
            }
        } else {
            val saved=mine && selected==1
            if(saved) item { OutlinedButton({nav.open("Saved stories")},Modifier.fillMaxWidth()) { Text("Saved stories") } }
            val posts=if(saved) m["Buzz"].filter { m.has("bookmarks","post_id",it.id) } else info.posts
            if(posts.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(vertical=24.dp),horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Text(if(saved) "No bookmarked posts yet." else "No posts yet.",color=colors.onSurfaceVariant)
                    if(mine && !saved) Button({nav.open("New post")}) { Text("Create your first post") }
                }
            }
            items(posts,key={it.id}) { BuzzCard(it,m) }
        }
    }
}
