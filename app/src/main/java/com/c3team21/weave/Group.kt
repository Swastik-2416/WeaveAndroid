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
import androidx.compose.ui.focus.*
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import org.json.JSONObject
import java.time.Instant

internal fun questions(rows:List<JSONObject>,group:String,status:String,tag:String,term:String,most:Boolean):List<JSONObject> {
    val filtered=rows.filter {
        it.field("community_id")==group && it.field("status")==status &&
            (tag.isEmpty() || tag in it.strings("tags")) &&
            (it.field("title")+" "+it.field("body")).contains(term.trim(),true)
    }
    return if(most) filtered.sortedByDescending { it.optInt("answer_count") } else filtered
}

internal fun communityEvents(events:List<TownEvent>,group:String,joined:Boolean)=
    events.filter {it.row.field("community_id")==group && (joined || it.public)}

@Composable fun GroupScreen(group:JSONObject,m:WeaveModel,modifier:Modifier) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    var term by rememberSaveable { mutableStateOf("") }
    var tag by rememberSaveable { mutableStateOf("") }
    var most by rememberSaveable { mutableStateOf(false) }
    val status=if(section==0) "open" else "resolved"
    val all=questions(m["questions"],group.id,status,"","",false)
    val rows=questions(all,group.id,status,tag,term,most)
    val joined=m.joined(group)
    val list=rememberLazyListState()
    Column(modifier.fillMaxSize().imePadding()) {
        Sections(listOf("Open","Resolved","Events","Pods"),section) {
            if(section!=it) { term=""; tag=""; section=it; list.requestScrollToItem(0) }
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),state=list,contentPadding=PaddingValues(16.dp),
            verticalArrangement=Arrangement.spacedBy(14.dp)) {
            when(section) {
                2 -> {
                    val events=communityEvents(m.town.events,group.id,joined)
                    item {
                        Action(if(joined) "Create event" else "Join to create an event") {
                            if(joined) m.navigator.open("Create Event",group) else m.navigator.open("About",group)
                        }
                    }
                    if(events.isEmpty()) item { Heading("No events yet") }
                    items(events,key={it.id}) { EventCard(it,m) }
                }
                3 -> {
                    val pods=m["pods"].filter { it.field("community_id")==group.id &&
                        runCatching { Instant.parse(it.field("expires_at"))>Instant.now() }.getOrDefault(false) }
                    if(m.user.isEmpty()) item { Action("Sign in to see live Pods") { m.navigator.open("Sign in") } }
                    else if(pods.isEmpty()) item { Heading("No live Pods here yet") }
                    else items(pods) { pod ->
                        Panel {
                            Text(pod.field("pod_type"),color=colors.primary)
                            Heading(pod.field("title"))
                            Text(pod.field("description"))
                            Text(pod.field("location"))
                            Text("Capacity · "+pod.optInt("member_cap"))
                        }
                    }
                }
                else -> {
                    item {
                        OutlinedTextField(term,{term=it},Modifier.fillMaxWidth(),singleLine=true,shape=CircleShape,
                            leadingIcon={Icon(Icons.Rounded.Search,null)},placeholder={Text("Search questions")})
                    }
                    if(all.isNotEmpty()) item {
                        Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            AssistChip({most=!most},{Text(if(most) "Most answers" else "Newest")},
                                leadingIcon={Icon(Icons.Rounded.Sort,"Sort questions")})
                            all.flatMap { it.strings("tags") }.distinct().forEach { value ->
                                FilterChip(tag==value,{tag=if(tag==value) "" else value},{Text("#$value")})
                            }
                        }
                    }
                    if(rows.isEmpty()) item {
                        Text(if(all.isEmpty()) "No $status questions yet." else "No questions match your search.",color=colors.onSurfaceVariant)
                    }
                    items(rows,key={it.id}) { question ->
                        Surface(onClick={m.navigator.open("Query",question)},shape=rounded) {
                            QuestionHeader(question,m,false)
                        }
                    }
                }
            }
        }
        if(section==0) Button({
            if(joined) m.navigator.open("Ask a question",group) else m.account("join this community") { m.navigator.open("About",group) }
        },Modifier.padding(horizontal=16.dp,vertical=10.dp).fillMaxWidth()) {
            Text(if(joined) "Ask a question" else "Join to ask a question")
        }
    }
}

@Composable private fun QuestionHeader(q:JSONObject,m:WeaveModel,detail:Boolean) {
    val author=m["people"].find { it.id==q.field("asker_id") }
    val name=m.name(q.field("asker_id"))
    Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Avatar(author,name,36.dp)
            Text(name,Modifier.weight(1f),fontWeight=FontWeight.SemiBold)
            Text(q.field("status").replaceFirstChar { it.uppercase() },color=colors.primary,fontSize=13.sp)
        }
        Text(q.field("title"),fontSize=19.sp,fontWeight=FontWeight.Bold)
        if(q.field("body")!=q.field("title")) Text(q.field("body"),maxLines=if(detail) Int.MAX_VALUE else 3,
            overflow=TextOverflow.Ellipsis,color=colors.onSurfaceVariant)
        Tags(q.strings("tags").map { "#$it" })
        if(!detail) Text("${q.optInt("answer_count")} answers",color=colors.primary,fontWeight=FontWeight.SemiBold)
    }
}

@Composable fun AskQuestion(group:JSONObject,m:WeaveModel,modifier:Modifier) {
    var title by rememberSaveable { mutableStateOf("") }
    var body by rememberSaveable { mutableStateOf("") }
    var tags by rememberSaveable { mutableStateOf("") }
    Column(modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Heading(group.field("name"))
        OutlinedTextField(title,{if(it.length<=200) title=it},Modifier.fillMaxWidth(),label={Text("Question")})
        OutlinedTextField(body,{if(it.length<=5000) body=it},Modifier.fillMaxWidth(),minLines=5,label={Text("Details")})
        OutlinedTextField(tags,{tags=it},Modifier.fillMaxWidth(),label={Text("Tags, separated by commas")})
        Button({m.ask(group,title,body,tags.split(',').map { it.trim().removePrefix("#") }.filter { it.isNotEmpty() }.distinct()) {
            if(m.navigator.stack.last().title=="Ask a question") m.navigator.back()
        }},Modifier.fillMaxWidth(),enabled=title.isNotBlank() && body.isNotBlank() && !m.busy) { Text("Post question") }
    }
}

@Composable fun QueryScreen(original:JSONObject,m:WeaveModel,modifier:Modifier) {
    val q=m["questions"].find { it.id==original.id } ?: original
    val group=q.field("community_id")
    val admin=m["community_memberships"].any { it.field("community_id")==group && it.field("role")=="admin" }
    var best by rememberSaveable { mutableStateOf(true) }
    var text by rememberSaveable { mutableStateOf("") }
    var parent by rememberSaveable { mutableStateOf<String?>(null) }
    var formal by rememberSaveable { mutableStateOf(false) }
    var loaded by remember(q.id,m.user) { mutableStateOf(false) }
    LaunchedEffect(m.busy,m.user) { if(!loaded && !m.busy) {loaded=true; m.loadAnswers(q.id)} }
    val answers=m.answers.filter { it.field("query_id")==q.id }
    val rows=remember(answers,best) { answerRows(answers,best) }
    val focus=remember { FocusRequester() }
    val manager=LocalFocusManager.current
    val open=q.field("status")=="open"
    Column(modifier.fillMaxSize().imePadding()) {
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(bottom=12.dp)) {
            item { QuestionHeader(q,m,true); HorizontalDivider(color=colors.surfaceVariant) }
            item {
                Row(Modifier.padding(horizontal=18.dp),verticalAlignment=Alignment.CenterVertically) {
                    Text("${answers.size} answers",Modifier.weight(1f),fontWeight=FontWeight.Bold)
                    TextButton({best=!best}) { Text(if(best) "Best" else "Newest"); Icon(Icons.Rounded.Sort,"Sort answers") }
                }
            }
            if(answers.isEmpty() && !m.busy) item { Text("No answers yet",Modifier.padding(18.dp)) }
            items(rows,key={it.first.id}) { (answer,depth) ->
                val id=answer.field("user_id")
                val accepted=answer.id==q.field("resolved_answer_id")
                val voted=m.has("votes","answer_id",answer.id)
                Column(Modifier.fillMaxWidth().padding(start=16.dp+depth*20.dp,end=16.dp,top=8.dp)) {
                    Text(m.name(id),fontWeight=FontWeight.Bold)
                    if(accepted) Text("✓ Accepted answer",color=colors.primary,fontWeight=FontWeight.Bold)
                    Text(answer.field("body"),Modifier.padding(top=6.dp).background(colors.surfaceVariant,RoundedCornerShape(14.dp)).padding(12.dp))
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        TextButton({m.account("upvote") {m.vote(answer)}},enabled=!m.busy) {
                            Icon(Icons.Rounded.ArrowUpward,"Upvote",tint=if(voted) colors.primary else colors.onSurfaceVariant)
                            Text(answer.optInt("upvote_count").toString())
                        }
                        if(open) TextButton({m.account("reply") { parent=answer.id; focus.requestFocus() }}) {Text("Reply")}
                    }
                    if(open && answer.field("message_type")=="answer" && (admin || (m.user==q.field("asker_id") && id!=m.user)))
                        TextButton({m.resolve(q,answer)},enabled=!m.busy) { Text("Mark as resolution") }
                }
            }
        }
        if(open && m.user.isEmpty()) Action("Sign in to answer") { m.navigator.open("Sign in") }
        else if(open) Surface(shadowElevation=4.dp) {
            Column(Modifier.padding(12.dp)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    if(parent!=null) {
                        Text("Replying to "+m.name(answers.find { it.id==parent }?.field("user_id").orEmpty()),Modifier.weight(1f))
                        IconButton({parent=null}) { Icon(Icons.Rounded.Close,"Cancel reply") }
                    } else { Checkbox(formal,{formal=it}); Text("Post as answer") }
                }
                Row(verticalAlignment=Alignment.CenterVertically) {
                    OutlinedTextField(text,{if(it.length<=5000) text=it},Modifier.weight(1f).focusRequester(focus),
                        maxLines=4,placeholder={Text("Write a response…")},readOnly=m.busy)
                    IconButton({m.answer(q,text,parent,parent==null && formal) {
                        text="";parent=null;formal=false;manager.clearFocus()
                    }},enabled=text.isNotBlank() && !m.busy) { Icon(Icons.Rounded.ArrowUpward,"Send") }
                }
            }
        }
    }
}

internal fun answerRows(rows:List<JSONObject>,best:Boolean):List<Pair<JSONObject,Int>> {
    val children=(if(best) rows.sortedByDescending { it.optInt("upvote_count") } else rows)
        .groupBy { it.field("parent_answer_id") }
    val result=mutableListOf<Pair<JSONObject,Int>>()
    val seen=mutableSetOf<String>()
    val pending=ArrayDeque<Pair<JSONObject,Int>>()
    fun enqueue(id:String,depth:Int) {
        children[id].orEmpty().asReversed().forEach { pending.addLast(it to depth.coerceAtMost(3)) }
    }
    enqueue("",0)
    while(pending.isNotEmpty()) {
        val item=pending.removeLast()
        if(!seen.add(item.first.id)) continue
        result.add(item)
        enqueue(item.first.id,item.second+1)
    }
    return result
}
