package com.c3team21.weave

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import org.json.JSONObject

@Composable fun Panel(content:@Composable ColumnScope.()->Unit) {
    Surface(shape=rounded) {
        Column(Modifier.fillMaxWidth().padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp),content=content)
    }
}

@Composable fun Login(m:WeaveModel) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    Panel {
        Heading("Sign in to Weave")
        Text("Use your existing account to join the conversation.",color=colors.onSurfaceVariant)
        OutlinedTextField(email,{email=it},Modifier.fillMaxWidth(),label={Text("Email")},singleLine=true)
        OutlinedTextField(password,{password=it},Modifier.fillMaxWidth(),label={Text("Password")},
            singleLine=true,visualTransformation=PasswordVisualTransformation())
        Button({m.login(email,password)},Modifier.fillMaxWidth(),enabled=!m.busy && email.isNotBlank() && password.isNotBlank()) {
            Text("Sign in")
        }
    }
}

@Composable fun ComposeText(label:String,m:WeaveModel,send:(String,()->Unit)->Unit) {
    var body by remember { mutableStateOf("") }
    Panel {
        OutlinedTextField(body,{if(it.length<=500) body=it},Modifier.fillMaxWidth(),label={Text(label)},maxLines=8)
        Button({send(body.trim()) { body="" }},enabled=body.isNotBlank() && !m.busy) { Text(label) }
    }
}

fun LazyListScope.social(page:Page,m:WeaveModel,nav:Navigator) {
    val title=page.title
    val row=page.row
    if(m.user.isEmpty() && title in listOf("Sign in","Profile","Chats","Messages","New post","Saved posts")) {
        item { Login(m) }

        return
    }
    when(title) {
        "Author" -> {
            item {
                val person=row!!
                Column(Modifier.fillMaxWidth().padding(vertical=16.dp),horizontalAlignment=androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    Avatar(person,person.field("name"),86.dp)
                    Heading(person.field("name"))
                    Text("@"+person.field("username"),color=colors.onSurfaceVariant)
                    if(person.field("bio").isNotBlank()) Text(person.field("bio"))
                }
                HorizontalDivider(color=colors.surfaceVariant)
                Text("Posts",Modifier.padding(top=16.dp),fontWeight=FontWeight.Bold)
            }
            items(m["Buzz"].filter { it.field("user_id")==row!!.id }) { BuzzCard(it,m) }
        }
        "Profile" -> {
            item {
                Panel {
                    Heading(m.name(m.user))
                    val me=m["people"].find { it.id==m.user }
                    Text("@"+me?.field("username").orEmpty())
                    Text(me?.field("bio").orEmpty())
                    Action("Saved stories") { nav.open("Saved stories") }
                    Action("Saved posts") { nav.open("Saved posts") }
                    Button({m.logout()},enabled=!m.busy) { Text("Sign out") }
                }
            }
            items(m["Buzz"].filter { it.field("user_id")==m.user }) { SocialCard("Buzz",it,m,nav) }
        }
        "Questions","Answers","Messages" -> {
            val target=row!!
            val (table,key,author)=when(title) {

                "Questions" -> Triple("community_queries","community_id","asker_id")
                "Answers" -> Triple("query_answers","query_id","user_id")
                else -> Triple("messages","conversation_id","sender_id")
            }

            val query="$table?$key=eq.${target.id}"
            item {
                LaunchedEffect(query,m.busy) { if(!m.busy && !m.isCurrent(query)) m.loadThread(query) }
                Action("Refresh") { m.loadThread(query) }
            }
            val receiver=target.other(m.user)
            if(m.user.isEmpty()) item {
                Action("Join the discussion") {
                    m.prompt="join the discussion"
                }
            } else if(title!="Messages" || target.optBoolean("is_group") || receiver!="") item {
                ComposeText(when(title) {
                    "Questions" -> "Ask a question"
                    "Answers" -> "Answer"

                    else -> "Send message"
                },m) { body,done ->
                    val values=mutableMapOf(key to target.id,author to m.user)
                    when(title) {
                        "Messages" -> { values["content"]=body; if(!target.optBoolean("is_group")) values["receiver_id"]=receiver }
                        "Questions" -> { values["title"]=body.take(100); values["body"]=body }
                        else -> values["body"]=body
                    }
                    m.send(table,values,done)
                }
            }
            if(m.isCurrent(query)) items(m.thread.asReversed()) { entry ->
                Panel {
                    Text(m.name(entry.field(author)),fontWeight=FontWeight.Bold,color=colors.primary)
                    if(title=="Questions") Heading(entry.field("title"))
                    Text(entry.field("body").ifEmpty { entry.field("content") })
                    if(title=="Questions") Action("Answers") { nav.open("Answers",entry) }
                }
            }
        }
        else -> {
            val list=if(title=="Saved posts") m["Buzz"].filter { m.has("bookmarks","post_id",it.id) } else m[title]
            item { Action("Refresh") { m.reload() } }
            if(list.isEmpty() && !m.busy) item { Text("Nothing here yet.") }
            items(list) { SocialCard(title,it,m,nav) }
        }
    }
}

fun JSONObject.other(user:String):String {
    val ids=optJSONArray("participant_ids") ?: return ""
    return List(ids.length()) { ids.getString(it) }.firstOrNull { it!=user }.orEmpty()
}

@Composable fun Photo(url:String) {
    if(url.startsWith("https://")) AsyncImage(url,null,Modifier.fillMaxWidth().height(190.dp),contentScale=ContentScale.Crop)
}

@Composable fun Toggle(m:WeaveModel,row:JSONObject,table:String,key:String,off:String,on:String) {
    val active=m.has(table,key,row.id)
    TextButton({
        if(m.user.isEmpty()) { m.prompt=off.lowercase(); return@TextButton }
        val values=mutableMapOf("user_id" to m.user,key to row.id)
        if(table=="event_participations" && !active) values["status"]="going"
        m.change(table,values,active)
    },enabled=!m.busy) { Text(if(active) on else off) }
}

@Composable fun Event(row:JSONObject,m:WeaveModel) {
    Panel {
        Photo(row.field("image_url"))
        Text(row.field("date")+"  "+row.field("time"),color=colors.primary,fontWeight=FontWeight.Bold)
        Heading(row.field("name"))
        Text(listOf("venue","location").map { row.field(it) }.filter { it!="" }.joinToString(" · "))
        Text(row.field("description"))
        Toggle(m,row,"event_participations","event_id","Join event","Going ✓ · Leave")
    }
}

@Composable fun SocialCard(type:String,row:JSONObject,m:WeaveModel,nav:Navigator) {
    when(type) {
        "InTown" -> Event(row,m)
        "Chats" -> Panel {
            Heading(row.field("group_name").ifBlank { m.name(row.other(m.user)) })
            Text(row.field("last_message"))
            Action("Open chat") { nav.open("Messages",row) }
        }
        "Community" -> Panel {
            Photo(row.field("cover_image_url"))
            Heading(row.field("name"))
            Text(row.field("about"))
            Row {
                val role=m["community_memberships"].find { it.field("community_id")==row.id }?.field("role")
                if(role==null || role.equals("member",true)) Toggle(m,row,"community_memberships","community_id","Join","Leave")
                else Text(role,Modifier.padding(12.dp))
                TextButton({nav.open("Questions",row)}) { Text("Questions") }
            }
        }
        else -> BuzzCard(row,m)
    }
}
