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
        else -> {
            val list=if(title=="InTown") m.town.feed(m.townFilter).map { it.row } else if(title=="Saved posts") m["Buzz"].filter { m.has("bookmarks","post_id",it.id) } else m[title]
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



@Composable fun SocialCard(type:String,row:JSONObject,m:WeaveModel,nav:Navigator) {
    when(type) {
        "InTown" -> Event(row,m)
        "Chats" -> Panel {
            Heading(row.field("group_name").ifBlank { m.name(row.other(m.user)) })
            Text(row.field("last_message"))
            Action("Open chat") { nav.open("Messages",row) }
        }
        "Community" -> CommunityCard(row,m,m.joined(row))
        else -> BuzzCard(row,m)
    }
}
