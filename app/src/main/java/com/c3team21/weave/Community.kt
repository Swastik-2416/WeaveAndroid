package com.c3team21.weave

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import org.json.JSONObject
import kotlin.math.ln

fun JSONObject.strings(key:String):List<String> {
    val array=optJSONArray(key) ?: return emptyList()
    return List(array.length()) { array.getString(it) }
}
fun WeaveModel.joined(group:JSONObject)=has("community_memberships","community_id",group.id)
fun WeaveModel.admin(group:JSONObject)=user.isNotBlank() && (group.field("created_by")==user ||
    this["community_memberships"].any {it.field("community_id")==group.id && it.field("role")=="admin"})
fun WeaveModel.members(group:JSONObject)=this["members"].filter { it.field("community_id")==group.id }
fun WeaveModel.categories(group:JSONObject):List<String> {
    val ids=this["links"].filter { it.field("community_id")==group.id }.map { it.field("tag_id") }
    return (this["tags"].filter { it.id in ids }.map { it.field("name") } + group.strings("categories"))
        .map { it.replace('_',' ').trim().replaceFirstChar { c -> c.uppercase() } }.distinctBy { it.lowercase() }
}

internal fun relevance(group:JSONObject,user:JSONObject?,count:Int):Double {
    fun norm(s:String)=s.lowercase().filter { it.isLetterOrDigit() }
    val interests=user?.strings("interests").orEmpty().map(::norm)
    val matches=group.strings("categories").count { norm(it) in interests }
    val local=group.field("state").isNotBlank() && group.field("state")==user?.field("state")
    return 4.0*matches+ln(1.0+count)+(if(local) 3.0 else 0.0)
}

@Composable fun Sections(labels:List<String>,selected:Int,choose:(Int)->Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=8.dp)) {
        labels.forEachIndexed { i,label ->
            SegmentedButton(selected==i,{choose(i)},SegmentedButtonDefaults.itemShape(i,labels.size),
                colors=SegmentedButtonDefaults.colors(activeContainerColor=colors.primary,activeContentColor=colors.onPrimary,
                    inactiveContainerColor=colors.surface,inactiveContentColor=colors.onSurfaceVariant),
                icon={},contentPadding=PaddingValues(horizontal=2.dp)) {
                Text(ui(label),maxLines=1,fontSize=if(labels.size>2) 13.sp else 15.sp)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun CommunityDirectory(m:WeaveModel,modifier:Modifier) {
    var selected by rememberSaveable { mutableIntStateOf(0) }
    LaunchedEffect(m.showFollowing) {
        if(m.showFollowing) { selected=1; m.showFollowing=false }
    }
    val explore=rememberLazyListState()
    val following=rememberLazyListState()
    val groups=remember(m.data,selected) {
        val visible=m["Community"].filter { m.joined(it)==(selected==1) }
        if(selected==1) visible.sortedBy { it.field("name").lowercase() }
        else visible.sortedByDescending { relevance(it,m["viewer"].firstOrNull(),m.members(it).size) }
    }
    Column(modifier.fillMaxSize()) {
        Sections(listOf("Explore","Following"),selected) { selected=it }
        PullToRefreshBox(m.busy && m.data.isEmpty(),m::reload,Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(),state=if(selected==0) explore else following,
                contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(18.dp)) {
                items(groups,key={it.id}) { CommunityCard(it,m,selected==1) }
                if(groups.isEmpty() && !m.busy) item {
                    Panel {
                        Heading(if(selected==1) "Your communities" else "No new communities")
                        if(selected==1 && m.user.isEmpty()) Action("Sign in to see your groups") {m.navigator.open("Sign in")}
                        else Action(if(selected==1) "Explore communities" else "View following") {selected=1-selected}
                    }
                }
            }
        }
    }
}

@Composable fun Cover(group:JSONObject,height:Dp) {
    val url=group.field("cover_image_url")
    Box(Modifier.fillMaxWidth().height(height).clip(androidx.compose.ui.graphics.RectangleShape).background(colors.secondary)) {
        Rangoli(Modifier.matchParentSize(),false)
        if(url.startsWith("https://")) AsyncImage(url,null,Modifier.matchParentSize(),contentScale=ContentScale.Crop)
        val state=group.field("state")
        if(state.isNotBlank()) Text(state,Modifier.align(Alignment.BottomStart).padding(12.dp)
            .background(Color.Black.copy(.64f),CircleShape).padding(horizontal=12.dp,vertical=5.dp),
            color=Color.White,fontWeight=FontWeight.Bold,fontSize=12.sp)
    }
}

@Composable fun Tags(values:List<String>) {
    if(values.isEmpty()) return
    Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        values.forEach { Text(it,Modifier.background(colors.surfaceVariant,CircleShape).padding(horizontal=10.dp,vertical=4.dp),
            color=colors.onSurfaceVariant,fontSize=12.sp,fontWeight=FontWeight.Medium) }
    }
}

@Composable fun CommunityCard(group:JSONObject,m:WeaveModel,joined:Boolean) {
    val count=m.members(group).size
    val public=group.optBoolean("is_public")
    Surface(onClick={m.navigator.open(if(joined) "Group" else "About",group)},shape=rounded,border=BorderStroke(1.dp,colors.surfaceVariant)) {
        Column {
            Cover(group,150.dp)
            Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(9.dp)) {
                Text(group.field("name"),fontWeight=FontWeight.Bold,fontSize=20.sp)
                Text(group.field("about"),color=colors.onSurfaceVariant,fontSize=14.sp,lineHeight=20.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                Tags(m.categories(group).take(3))
                HorizontalDivider(color=colors.surfaceVariant)
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Rounded.Group,null,Modifier.size(18.dp),tint=colors.primary)
                    Text(if(count==1) "1 member" else "$count members",fontSize=13.sp,fontWeight=FontWeight.SemiBold)
                    Spacer(Modifier.weight(1f))
                    Icon(if(public) Icons.Rounded.Public else Icons.Rounded.Lock,null,Modifier.size(16.dp),tint=colors.onSurfaceVariant)
                    Text(if(public) "Public" else "Private",fontSize=13.sp)
                }
            }
        }
    }
}

@Composable fun AboutGroup(group:JSONObject,m:WeaveModel,modifier:Modifier) {
    val members=m.members(group)
    val joined=m.joined(group)
    var confirm by remember { mutableStateOf(false) }
    fun membership(remove:Boolean) {
        val values=mutableMapOf("community_id" to group.id,"user_id" to m.user)
        if(!remove) values["role"]="member"
        m.change("community_memberships",values,remove) {
            if(!remove) m.showFollowing=true
            if(m.navigator.stack.last().title=="About") {
                m.navigator.back()
                if(remove && m.navigator.stack.last().title=="Group") m.navigator.back()
            }
        }
    }
    Column(modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            item { Box(Modifier.clip(rounded)) { Cover(group,196.dp) } }
            item { Text(group.field("name"),fontSize=27.sp,fontWeight=FontWeight.Bold) }
            item { Tags(m.categories(group)) }
            item { Heading("About"); Text(group.field("about"),Modifier.padding(top=8.dp),lineHeight=24.sp) }
            val rules=group.strings("rules").ifEmpty { group.strings("rules_and_guidelines") }
            if(rules.isNotEmpty()) item { Heading("Rules and guidelines") }
            itemsIndexed(rules) { i,rule -> Row { Text("${i+1}.  ",color=colors.primary,fontWeight=FontWeight.Bold); Text(rule) } }
            if(m.admin(group)) item {CommunityAdmin(group,m)}
            item {
                Heading("Participants")
                Row(Modifier.fillMaxWidth().clickable {m.navigator.open("Participants",group)}.padding(vertical=12.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Row(horizontalArrangement=Arrangement.spacedBy((-8).dp)) {
                        members.take(3).forEach { member ->
                            val id=member.field("user_id")
                            Avatar(m["people"].find { it.id==id },m.name(id),36.dp)
                        }
                    }
                    Text("${members.size} members",Modifier.weight(1f).padding(start=12.dp))
                    Icon(Icons.Rounded.ChevronRight,"View participants")
                }
                if(joined && members.any { it.field("user_id")==m.user && it.field("role")=="member" })
                    TextButton({confirm=true}) { Text("Leave group",color=colors.error) }
            }
        }
        Row(Modifier.fillMaxWidth().padding(14.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            if(!joined && group.optBoolean("is_public")) Button({
                m.account("join this community") { membership(false) }
            },Modifier.weight(1f),enabled=!m.busy) { Text(ui("Join Group")) }
            OutlinedButton({
                if(m.navigator.stack.getOrNull(m.navigator.stack.lastIndex-1)?.title=="Group") m.navigator.back()
                else m.navigator.open("Group",group)
            },Modifier.weight(1f)) { Text(ui("See Group")) }
        }
    }
    if(confirm) AlertDialog(onDismissRequest={confirm=false},title={Text("Leave this group?")},
        dismissButton={TextButton({confirm=false}) { Text(ui("Cancel")) }},
        confirmButton={TextButton({confirm=false;membership(true)}) {Text(ui("Leave"))}})
}

fun LazyListScope.participants(group:JSONObject,m:WeaveModel) {
    items(m.members(group).sortedByDescending { it.optInt("points_total") }) { member ->
        val profile=m["people"].find { it.id==member.field("user_id") }
        if(profile!=null) Row(Modifier.fillMaxWidth().clickable { m.navigator.open("Author",profile) },
            verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { Author(profile,false,m) }
            Text(member.field("role").replaceFirstChar { it.uppercase() },color=colors.primary)
        }
    }
}

@Composable private fun CommunityAdmin(group:JSONObject,m:WeaveModel) {
    var delete by remember {mutableStateOf("")}
    Panel {
        Heading("Admin settings")
        TextButton({m.navigator.open("Manage Members",group)}) {Text("Add or manage members")}
        TextButton({m.navigator.open("Edit Community",group)}) {Text("Edit community")}
        TextButton({delete="group chat"}) {Text(ui("Delete group chat"),color=colors.error)}
        if(group.field("created_by")==m.user) TextButton({delete="community"}) {Text(ui("Delete community"),color=colors.error)}
    }
    if(delete.isNotBlank()) AlertDialog(onDismissRequest={delete=""},title={Text("Delete this $delete?")},
        text={Text("This permanently deletes the $delete for everyone.")},
        dismissButton={TextButton({delete=""}) {Text(ui("Cancel"))}},
        confirmButton={TextButton({
            if(delete=="group chat") m.deleteCommunityChat(group)
            else m.change("communities",mapOf("id" to group.id,"created_by" to m.user),true) {
                if(m.navigator.stack.last().row?.id==group.id) m.navigator.tab("Community")
            }
            delete=""
        },enabled=!m.busy) {Text(ui("Delete"),color=colors.error)}})
}

@Composable fun ManageMembers(group:JSONObject,m:WeaveModel,modifier:Modifier) {
    if(!m.admin(group)) {Text("Admin access required",modifier);return}
    var add by rememberSaveable {mutableStateOf(false)}
    var query by rememberSaveable {mutableStateOf("")}
    var selected by remember {mutableStateOf("")}
    val members=m.members(group).associateBy {it.field("user_id")}
    val ids=if(add) m["following"].map {it.field("following_id")}.filterNot {it in members} else members.keys.toList()
    val filtered=ids.filter {m.name(it).contains(query.trim(),true)}
    Column(modifier.fillMaxSize().imePadding()) {
        Sections(listOf("Members","Add members"),if(add) 1 else 0) {add=it==1;query=""}
        OutlinedTextField(query,{query=it},Modifier.fillMaxWidth().padding(horizontal=16.dp),label={Text("Find a person")},singleLine=true)
        LazyColumn(Modifier.weight(1f),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            if(filtered.isEmpty()) item {Text(if(add && query.isEmpty()) "No more people you follow to add." else "No matches")}
            items(filtered,key={it}) {id ->
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Avatar(m["people"].find {it.id==id},m.name(id),40.dp)
                    Text(m.name(id),Modifier.weight(1f))
                    if(id==group.field("created_by") || members[id]?.field("role")=="admin") Text("Admin")
                    else TextButton({selected=id},enabled=!m.busy) {Text(if(add) "Add" else "Remove")}
                }
            }
        }
    }
    if(selected.isNotBlank()) AlertDialog(onDismissRequest={selected=""},
        title={Text((if(add) "Add " else "Remove ")+m.name(selected)+"?")},
        dismissButton={TextButton({selected=""}) {Text(ui("Cancel"))}},
        confirmButton={TextButton({
            val values=mutableMapOf("community_id" to group.id,"user_id" to selected)
            if(add) values["role"]="member"
            m.change("community_memberships",values,!add)
            selected=""
        },enabled=!m.busy) {Text(ui("Confirm"))}})
}
