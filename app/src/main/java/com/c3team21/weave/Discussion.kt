package com.c3team21.weave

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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.focus.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import org.json.JSONObject

internal data class Branch(val row:JSONObject,val depth:Int,val replies:Int,val continuing:Set<Int>)

// Index once per refresh. The same tree backs post detail and a focused thread.
internal class DiscussionTree(rows:List<JSONObject>) {
    private val children=rows.groupBy { it.field("parent_comment_id") }
    private val byId=rows.associateBy { it.id }
    fun visible(root:String?,hidden:Set<String>):List<Branch> = buildList {
        val visited=mutableSetOf<String>()
        fun addBranch(row:JSONObject,depth:Int,lines:Set<Int> = emptySet()) {
            if(!visited.add(row.id)) return
            val replies=children[row.id].orEmpty()
            add(Branch(row,depth,replies.size,lines))
            if(depth<3 && row.id !in hidden) replies.forEachIndexed { i,child ->
                addBranch(child,depth+1,if(i<replies.lastIndex) lines+depth else lines)
            }
        }
        if(root==null) children[""].orEmpty().forEach { addBranch(it,0) }
        else byId[root]?.let { addBranch(it,0) }
    }
}

@Composable fun Discussion(page:Page,m:WeaveModel,modifier:Modifier) {
    val post=page.row!!
    val comments=m.discussions[post.id]
    val tree=remember(comments) { DiscussionTree(comments.orEmpty()) }
    var hidden by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
    val rows=remember(tree,hidden,page.branch) { tree.visible(page.branch,hidden.toSet()) }
    val list=rememberLazyListState()
    var text by rememberSaveable { mutableStateOf("") }
    var target by rememberSaveable { mutableStateOf<String?>(null) }
    var sent by rememberSaveable { mutableStateOf<String?>(null) }
    var focus by rememberSaveable { mutableStateOf(page.focus && m.user.isNotEmpty()) }
    val input=remember { FocusRequester() }
    val keyboard=LocalSoftwareKeyboardController.current
    val focusManager=LocalFocusManager.current
    val parent=target ?: page.branch
    val reply=comments?.find { it.id==parent }
    val header=if(page.branch==null) 2 else 0
    var loaded by remember(post.id,m.user) { mutableStateOf(false) }
    LaunchedEffect(m.busy,m.user) {
        if(!loaded && !m.busy) { loaded=true; m.loadDiscussion(post.id) }
    }
    LaunchedEffect(focus,m.user) {
        if(focus && m.user.isNotEmpty()) {
            input.requestFocus()
            keyboard?.show()
            focus=false
        }
    }
    // A keyboard resize can cover the tapped reply. Keep that parent in view
    // without moving the list as the user types or browses other replies.
    val imeOpen=WindowInsets.ime.getBottom(LocalDensity.current)>0
    LaunchedEffect(imeOpen,parent) {
        if(imeOpen && parent!=null) {
            val index=rows.indexOfFirst { it.row.id==parent }
            if(index>=0) list.animateScrollToItem(index+header)
        }
    }
    LaunchedEffect(sent,rows) {
        val index=rows.indexOfFirst { it.row.id==sent }
        if(index>=0) {
            list.animateScrollToItem(index+header)
            sent=null
        }
    }
    fun compose(id:String?) {
        target=id
        focus=true
        if(m.user.isEmpty()) m.prompt=if(id==null) "comment" else "reply"
    }
    Column(modifier.fillMaxSize().imePadding().background(colors.background)) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,contentPadding=PaddingValues(bottom=20.dp)) {
            if(page.branch==null) {
                item("post") { BuzzCard(post,m,true) { compose(null) } }
                item("heading") {
                    Text("COMMENTS",Modifier.padding(start=20.dp,top=22.dp,bottom=12.dp),
                        fontWeight=FontWeight.Bold,fontSize=12.sp,letterSpacing=2.sp,color=colors.onSurfaceVariant)
                }
            }
            if(rows.isEmpty()) item {
                Box(Modifier.fillMaxWidth().padding(24.dp),contentAlignment=Alignment.Center) {
                    when {
                        m.busy -> CircularProgressIndicator(Modifier.size(24.dp))
                        comments==null -> TextButton({m.loadDiscussion(post.id)}) { Text("Retry loading comments") }
                        page.branch!=null -> Text("Thread unavailable")
                        else -> Text("Be the first to comment",color=colors.onSurfaceVariant)
                    }
                }
            }
            items(rows,key={it.row.id}) { branch ->
                val row=branch.row
                CommentRow(branch,m,row.id in hidden,
                    collapse={hidden=ArrayList(if(row.id in hidden) hidden-row.id else hidden+row.id)},
                    reply={compose(row.id)},
                    open={m.navigator.thread(post,row.id)})
            }
        }
        Surface(color=colors.surface,shadowElevation=6.dp) {
            if(m.user.isEmpty()) {
                Row(Modifier.fillMaxWidth().clickable { compose(parent) }.padding(18.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Icon(Icons.Rounded.PersonAdd,null,tint=colors.primary)
                    Text("Sign in to join the conversation",Modifier.weight(1f),color=colors.primary,fontWeight=FontWeight.Medium)
                    Icon(Icons.Rounded.ChevronRight,null,tint=colors.primary)
                }
            } else {
                Column(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=8.dp)) {
                    if(parent!=null) Row(verticalAlignment=Alignment.CenterVertically) {
                        Text(if(reply==null) "Reply unavailable" else "Replying to "+m.name(reply.field("user_id")),
                            Modifier.weight(1f),color=colors.primary,maxLines=1,overflow=TextOverflow.Ellipsis)
                        if(target!=null) IconButton({target=null}) { Icon(Icons.Rounded.Close,"Cancel reply") }
                    }
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        TextField(text,{if(it.codePointCount(0,it.length)<=2000) text=it},
                            Modifier.weight(1f).focusRequester(input),shape=RoundedCornerShape(24.dp),
                            placeholder={Text(if(parent==null) "Add a comment…" else "Write a reply…")},
                            maxLines=4,readOnly=m.busy,
                            colors=TextFieldDefaults.colors(focusedContainerColor=colors.surfaceVariant,
                                unfocusedContainerColor=colors.surfaceVariant,focusedIndicatorColor=Color.Transparent,
                                unfocusedIndicatorColor=Color.Transparent))
                        FilledIconButton({
                            val selected=parent
                            m.comment(post.id,selected,text) { id ->
                                focusManager.clearFocus()
                                text=""
                                target=null
                                hidden=arrayListOf()
                                val deep=rows.any { it.row.id==selected && it.depth==3 }
                                if(deep && selected!=null && m.navigator.stack.last()===page)
                                    m.navigator.thread(post,selected)
                                else sent=id
                            }
                        },enabled=!m.busy && text.isNotBlank() && (parent==null || reply!=null)) {
                            Icon(Icons.Rounded.ArrowUpward,"Send")
                        }
                    }
                }
            }
        }
    }
}

@Composable private fun CommentRow(branch:Branch,m:WeaveModel,collapsed:Boolean,
    collapse:()->Unit,reply:()->Unit,open:()->Unit) {
    val row=branch.row
    val author=m["people"].find { it.id==row.field("user_id") }
    val name=m.name(row.field("user_id"))
    val depth=branch.depth
    val size=if(depth==0) 36.dp else 28.dp
    val line=colors.onSurfaceVariant.copy(alpha=.38f)
    val top=if(depth==0) 12.dp else 4.dp
    val indent=32.dp
    // Each row paints the uninterrupted portions of its ancestors' stems.
    // The last sibling terminates its parent's line at the elbow.
    Column(Modifier.fillMaxWidth().padding(horizontal=20.dp).drawBehind {
        fun axis(level:Int) = (indent*level + if(level==0) 18.dp else 14.dp).toPx()
        val y=(top+24.dp).toPx()
        val stroke=1.5.dp.toPx()
        branch.continuing.forEach { level ->
            drawLine(line,Offset(axis(level),0f),Offset(axis(level),this.size.height),stroke)
        }
        if(depth>0) {
            val x=axis(depth-1)
            val radius=8.dp.toPx()
            val elbow=Path().apply {
                moveTo(x,0f)
                lineTo(x,y-radius)
                quadraticTo(x,y,x+radius,y)
                lineTo((indent*depth).toPx(),y)
            }
            drawPath(elbow,line,style=Stroke(stroke))
        }
        if(!collapsed && branch.replies>0 && depth<3) {
            drawLine(line,Offset(axis(depth),y+size.toPx()/2),Offset(axis(depth),this.size.height),stroke)
        }
    }.padding(start=indent*depth,top=top,bottom=4.dp)) {
            Row(Modifier.heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Avatar(author,name,size) { if(author!=null) m.navigator.open("Author",author) }
                Text(name,Modifier.weight(1f).clickable {
                    if(collapsed) collapse() else if(author!=null) m.navigator.open("Author",author)
                },fontWeight=FontWeight.SemiBold,maxLines=1,overflow=TextOverflow.Ellipsis)
                if(collapsed) TextButton(collapse) { Text("Expand") }
                else Options(row,m,"comment")
            }
            if(!collapsed) Column(Modifier.padding(start=size+10.dp)) {
                Surface(onClick=collapse,shape=RoundedCornerShape(12.dp),color=colors.surfaceVariant) {
                    Text(row.field("body"),Modifier.padding(horizontal=12.dp,vertical=10.dp),fontSize=15.sp,lineHeight=22.sp)
                }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    var liked by rememberSaveable(row.id,m.user) { mutableStateOf(false) }
                    TextButton({m.account("like this comment") { liked=!liked }},contentPadding=PaddingValues(4.dp)) {
                        Icon(Icons.Rounded.ThumbUp,"Like comment",Modifier.size(16.dp),tint=if(liked) colors.primary else colors.onSurfaceVariant)
                        Text(" "+(row.optInt("like_count")+if(liked) 1 else 0),color=colors.onSurfaceVariant)
                    }
                    TextButton(reply) { Text(ui("Reply")) }
                }
                if(depth==3 && branch.replies>0) TextButton(open) {
                    Text(ui("Read more"))
                    Icon(Icons.Rounded.ChevronRight,null)
                }
            }
        }
    }
