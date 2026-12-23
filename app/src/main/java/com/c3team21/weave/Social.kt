package com.c3team21.weave

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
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
        OutlinedTextField(email,{email=it},Modifier.fillMaxWidth(),label={Text(ui("Email"))},singleLine=true)
        OutlinedTextField(password,{password=it},Modifier.fillMaxWidth(),label={Text(ui("Password"))},
            singleLine=true,visualTransformation=PasswordVisualTransformation())
        Button({m.login(email,password)},Modifier.fillMaxWidth(),enabled=!m.busy && email.isNotBlank() && password.isNotBlank()) {
            Text(ui("Sign in"))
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
