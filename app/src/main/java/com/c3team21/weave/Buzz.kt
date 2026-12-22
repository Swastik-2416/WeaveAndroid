package com.c3team21.weave

import android.content.Intent
import android.net.Uri
import android.text.format.DateUtils
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import org.json.JSONObject
import java.time.Instant
import kotlin.math.*

private fun JSONObject.timestamp() = runCatching { Instant.parse(field("created_at")).toEpochMilli() }.getOrDefault(0L)

// Preserve server ordering, suppress duplicate plain reposts and cap repeated authors.
fun rankBuzz(posts:List<JSONObject>, ranking:List<JSONObject>?):List<JSONObject> {
    val byId=posts.associateBy { it.id }
    val now=System.currentTimeMillis()
    val sorted=ranking?.mapNotNull { byId[it.field("post_id")] } ?: posts.sortedByDescending {
        val hours=max(0.0,(now-it.timestamp())/3600000.0)
        ln(2.0+it.optInt("like_count")+2*it.optInt("comment_count")+.5*it.optInt("shares"))/(hours+2).pow(1.4)
    }
    val seen=mutableSetOf<String>()
    val queue=sorted.filter {
        val shared=it.field("repost_of_post_id").takeIf { id -> id.isNotBlank() && it.field("content").isBlank() } ?: it.id
        val fresh=seen.add(shared)
        seen.add(it.id)
        fresh
    }.toMutableList()
    val result=mutableListOf<JSONObject>()
    while(queue.isNotEmpty()) {
        val recent=result.takeLast(9).map { it.field("user_id") }
        val pick=queue.indexOfFirst { row ->
            val author=row.field("user_id")
            recent.lastOrNull()!=author && recent.count { it==author }<2
        }
        result.add(queue.removeAt(max(0,pick)))
    }
    return result
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun BuzzFeed(m:WeaveModel,modifier:Modifier) {
    var refreshing by remember { mutableStateOf(false) }
    LaunchedEffect(m.busy) { if(!m.busy) refreshing=false }
    val feed=if(m.latest) m["Buzz"] else m.ranked
    val forYou=rememberLazyListState()
    val latest=rememberLazyListState()
    val list=if(m.latest) latest else forYou
    Column(modifier.fillMaxSize()) {
        PrimaryTabRow(selectedTabIndex=if(m.latest) 1 else 0,containerColor=colors.background,
            divider={ HorizontalDivider(color=colors.surfaceVariant) }) {
            listOf("For You","Latest").forEachIndexed { i,label ->
                Tab(selected=m.latest==(i==1),onClick={m.latest=i==1},
                    selectedContentColor=colors.primary,unselectedContentColor=colors.onSurfaceVariant,
                    text={ Text(label,fontWeight=FontWeight.SemiBold) })
            }
        }
        PullToRefreshBox(isRefreshing=refreshing,onRefresh={refreshing=true;m.reload()},modifier=Modifier.fillMaxSize()) {
            if(m.data.isEmpty() && m.busy) CircularProgressIndicator(Modifier.align(Alignment.Center))
            LazyColumn(Modifier.fillMaxSize(),state=list,contentPadding=PaddingValues(14.dp),
                verticalArrangement=Arrangement.spacedBy(18.dp)) {
                if(feed.isEmpty() && !m.busy && m.error.isEmpty()) item { Text("No posts yet") }
                items(feed,key={it.id}) { BuzzCard(it,m) }
            }
        }
    }
}

private fun String.source()=when {
    startsWith("https://") -> this
    matches(Regex("(Post|Buzz)[0-9]+")) -> "file:///android_asset/buzz/$this.jpg"
    else -> null
}

@Composable fun Author(row:JSONObject,isPost:Boolean,m:WeaveModel) {
    val person=if(isPost) m["people"].find { it.id==row.field("user_id") } else row
    val name=person?.field("name").orEmpty().ifBlank { "Weave member" }
    val time=row.timestamp()
    Row(Modifier.clip(RoundedCornerShape(12.dp)).clickable(enabled=isPost && person!=null) {
        m.navigator.open("Author",person)
    },verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Avatar(person,name,50.dp)
        Column {
            Text(name,maxLines=1,overflow=TextOverflow.Ellipsis,fontWeight=FontWeight.Bold)
            Text(if(isPost && time>0) DateUtils.getRelativeTimeSpanString(time,System.currentTimeMillis(),60000).toString()
                else "@"+person?.field("username").orEmpty(),fontSize=13.sp,color=colors.onSurfaceVariant)
        }
    }
}

@Composable private fun Gallery(row:JSONObject,detail:Boolean=false,open:(()->Unit)?=null) {
    val media=row.optJSONArray("media_name") ?: return
    val urls=List(media.length()) { media.optString(it) }.filterNot { it.endsWith("_thumb.jpg") }.mapNotNull { it.source() }
    if(urls.isEmpty()) return
    val pager=rememberPagerState { urls.size }
    val context=LocalContext.current
    var enlarged by remember(row.id) { mutableStateOf<String?>(null) }
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(colors.surfaceVariant)) {
        HorizontalPager(pager) { i ->
            val video=row.field("post_type")=="video" || urls[i].contains(".mp4") || urls[i].contains(".mov")
            Box(Modifier.fillMaxWidth().height(if(detail) 320.dp else 360.dp).clickable {
                if(video) {
                    runCatching { context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse(urls[i]))) }
                        .onFailure { android.widget.Toast.makeText(context,"No video player available",0).show() }
                } else if(open!=null) open() else enlarged=urls[i]
            },contentAlignment=Alignment.Center) {
                if(video) Icon(Icons.Rounded.PlayCircle,"Play video",Modifier.size(56.dp))
                else {
                    var failed by remember(urls[i]) { mutableStateOf(false) }
                    if(failed) Text("Image unavailable",color=colors.onSurfaceVariant)
                    else AsyncImage(urls[i],"Post image",Modifier.fillMaxSize(),contentScale=ContentScale.Crop,
                        onError={failed=true})
                }
            }
        }
        if(urls.size>1) Text("${pager.currentPage+1} / ${urls.size}",Modifier.align(Alignment.TopEnd).padding(10.dp)
            .background(Color.Black.copy(alpha=.64f),CircleShape).padding(horizontal=10.dp,vertical=4.dp),color=Color.White,fontSize=12.sp)
    }
    enlarged?.let { url ->
        Dialog({enlarged=null}) {
            AsyncImage(url,"Close image",Modifier.fillMaxWidth().clickable { enlarged=null })
        }
    }
}

@Composable fun BuzzCard(row:JSONObject,m:WeaveModel,detail:Boolean=false,focus:()->Unit={}) {
    val post=m["Buzz"].firstOrNull { it.id==row.id } ?: row
    val text=post.field("content")
    val liked=m.has("likes","post_id",row.id)
    val saved=m.has("bookmarks","post_id",row.id)
    fun toggle(table:String,active:Boolean,action:String) {
        m.account(action) { m.change(table,mapOf("user_id" to m.user,"post_id" to row.id),active) }
    }
    fun open() { if(!detail) m.navigator.post(post) }
    Surface(shape=if(detail) RectangleShape else RoundedCornerShape(20.dp),
        color=if(detail) colors.background else colors.surface,
        border=if(detail) null else BorderStroke(1.dp,colors.surfaceVariant)) {
        Column(Modifier.fillMaxWidth().padding(horizontal=if(detail) 20.dp else 16.dp).padding(top=16.dp,bottom=8.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.weight(1f)) { Author(post,true,m) }
                Options(post,m,"post")
            }
            if(text.isNotBlank()) Text(text,Modifier.fillMaxWidth().clickable(enabled=!detail) { open() },
                fontSize=16.sp,lineHeight=23.sp,maxLines=if(detail) Int.MAX_VALUE else 7,overflow=TextOverflow.Ellipsis)
            Gallery(post,detail,if(detail) null else ::open)
            m["Buzz"].find { it.id==post.field("repost_of_post_id") }?.let { original ->
                Surface(onClick={m.navigator.post(original)},shape=RoundedCornerShape(16.dp),color=colors.surfaceVariant) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(m.name(original.field("user_id")),fontWeight=FontWeight.Bold)
                        Text(original.field("content"),maxLines=4,overflow=TextOverflow.Ellipsis)
                        Gallery(original)
                    }
                }
            }
            m["InTown"].find { it.id==post.field("shared_event_id") }?.let { Event(it,m) }
            if(detail) HorizontalDivider(color=colors.surfaceVariant)
            Row(verticalAlignment=Alignment.CenterVertically) {
                IconButton({toggle("likes",liked,"like this post")},enabled=!m.busy) {
                    Icon(if(liked) Icons.Rounded.ThumbUp else Icons.Outlined.ThumbUp,if(liked) "Unlike" else "Like",tint=colors.primary)
                }
                Text(post.optInt("like_count").toString(),fontWeight=FontWeight.SemiBold)
                Spacer(Modifier.width(18.dp))
                IconButton({if(detail) focus() else m.navigator.post(post,true)}) {
                    Icon(Icons.Outlined.ChatBubbleOutline,if(detail) "Write a comment" else "Comments",tint=colors.primary)
                }
                Text((m.discussions[post.id]?.size ?: post.optInt("comment_count")).toString(),fontWeight=FontWeight.SemiBold)
                Spacer(Modifier.weight(1f))
                IconButton({toggle("bookmarks",saved,"save this post")},enabled=!m.busy) {
                    Icon(if(saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,"Save post",tint=colors.primary)
                }
            }
        }
    }
}

@Composable fun Avatar(person:JSONObject?,name:String,size:Dp,click:(()->Unit)?=null) {
    Box(Modifier.size(size).clip(CircleShape).background(colors.surfaceVariant)
        .then(if(click==null) Modifier else Modifier.clickable(onClick=click)),contentAlignment=Alignment.Center) {
        Text(name.take(1).uppercase(),fontWeight=FontWeight.Bold,color=colors.primary)
        AsyncImage(person?.field("profile_picture")?.source(),null,Modifier.matchParentSize(),contentScale=ContentScale.Crop)
    }
}

@Composable fun Options(row:JSONObject,m:WeaveModel,type:String) {
    val context=LocalContext.current
    var expanded by remember { mutableStateOf(false) }
    var reporting by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val mine=row.field("user_id")==m.user && m.user.isNotEmpty()
    val content=row.field(if(type=="post") "content" else "body")
    Box {
        IconButton({expanded=true}) { Icon(Icons.Rounded.MoreHoriz,"More options",tint=colors.onSurfaceVariant) }
        DropdownMenu(expanded,{expanded=false},containerColor=colors.surface) {
            if(content.isNotBlank()) DropdownMenuItem(text={Text("Share")},onClick={
                expanded=false
                context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    this.type="text/plain"
                    putExtra(Intent.EXTRA_TEXT,m.name(row.field("user_id"))+" on Weave\n\n"+content)
                },"Share $type"))
            })
            if(mine) DropdownMenuItem(text={Text("Delete $type",color=colors.error)},onClick={expanded=false;deleting=true})
            else DropdownMenuItem(text={Text("Report $type")},onClick={
                expanded=false
                m.account("report this $type") { reporting=true }
            })
        }
    }
    if(deleting) AlertDialog(onDismissRequest={deleting=false},containerColor=colors.surface,
        title={Text("Delete this $type?")},text={Text("This cannot be undone.")},
        dismissButton={TextButton({deleting=false}) {Text("Cancel")}},
        confirmButton={TextButton({
            deleting=false
            m.change(type+"s",mapOf("id" to row.id,"user_id" to m.user),true) {
                if(type=="comment") {
                    val id=row.field("post_id")
                    m.discussions[id]=m.discussions[id].orEmpty().filterNot { it.id==row.id }
                } else if(m.navigator.stack.last().row?.id==row.id) m.navigator.back()
            }
        },enabled=!m.busy) {Text("Delete",color=colors.error)}})
    if(reporting) AlertDialog(onDismissRequest={reporting=false},containerColor=colors.surface,
        title={Text("Report $type")},text={
            Column {
                mapOf("spam" to "Spam","misleading_fake" to "Misleading or fake","inappropriate_content" to "Inappropriate content",
                    "harassment" to "Harassment","safety_concern" to "Safety concern","other" to "Other").forEach { (key,label) ->
                    TextButton({reporting=false;m.report(type,row.id,key)},enabled=!m.busy) { Text(label) }
                }
            }
        },confirmButton={TextButton({reporting=false}) {Text("Cancel")}})
}

@Composable fun PostComposer(m:WeaveModel,modifier:Modifier) {
    var text by rememberSaveable(m.user) { mutableStateOf(m.draft()) }
    val person=m["people"].find { it.id==m.user }
    val count=text.codePointCount(0,text.length)
    Column(modifier.fillMaxSize().imePadding().padding(horizontal=18.dp,vertical=12.dp),
        verticalArrangement=Arrangement.spacedBy(12.dp)) {
        if(person!=null) Author(person,false,m)
        TextField(text,{if(it.codePointCount(0,it.length)<=5000) text=it},
            Modifier.fillMaxWidth().weight(1f),readOnly=m.busy,
            placeholder={Text("Write a caption…")},shape=RoundedCornerShape(18.dp),
            colors=TextFieldDefaults.colors(focusedContainerColor=colors.surface,unfocusedContainerColor=colors.surface,
                focusedIndicatorColor=Color.Transparent,unfocusedIndicatorColor=Color.Transparent))
        Row(verticalAlignment=Alignment.CenterVertically) {
            TextButton({
                m.saveDraft(text)
                m.navigator.back()
            },enabled=!m.busy) { Text("Save draft") }
            Spacer(Modifier.weight(1f))
            Text("$count / 5000",color=colors.onSurfaceVariant,fontSize=12.sp,modifier=Modifier.padding(end=12.dp))
            Button({m.publish(text) { if(m.navigator.stack.last().title=="New post") m.navigator.back() }},
                enabled=!m.busy && text.isNotBlank()) { Text("Post") }
        }
    }
}
