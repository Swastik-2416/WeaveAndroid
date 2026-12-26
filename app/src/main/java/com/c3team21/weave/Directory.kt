package com.c3team21.weave

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import org.json.JSONObject

@Composable internal fun Directory(page:Page,m:WeaveModel,modifier:Modifier) {
    var query by rememberSaveable { mutableStateOf("") }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    val composing=page.title=="New message"
    val inbox=page.title=="Chats"
    val sections=listOf("Buzz","Community","InTown","People")
    val section=if(composing) "People" else sections[selected]
    val term=query.trim()
    var retry by remember { mutableIntStateOf(0) }
    var results by remember(term,section) { mutableStateOf(emptyList<JSONObject>()) }
    var loading by remember(term,section) { mutableStateOf(!inbox && term.isNotEmpty()) }
    var failed by remember(term,section) { mutableStateOf(false) }
    LaunchedEffect(term,section,retry) {
        if(inbox || term.isEmpty()) return@LaunchedEffect
        loading=true
        failed=false
        try {
            delay(300)
            results=m.searchDirectory(section,term.removePrefix(if(section=="People") "@" else ""))
        } catch(e:CancellationException) { throw e }
        catch(e:Exception) { failed=true }
        finally {loading=false}
    }
    Column(modifier.fillMaxSize().imePadding()) {
        OutlinedTextField(query,{query=it.take(200)},Modifier.fillMaxWidth().padding(horizontal=16.dp),
            singleLine=true,label={Text(when { inbox -> "Search conversations"; composing -> "Find a person"; else -> "Search Weave" })},
            leadingIcon={Icon(Icons.Rounded.Search,null)},trailingIcon={
                if(query.isNotEmpty()) IconButton({query=""}) { Icon(Icons.Rounded.Close,"Clear search") }
            })
        if(inbox) TextButton({m.navigator.open("New message")},Modifier.padding(horizontal=16.dp)) {
            Icon(Icons.Rounded.Edit,null); Spacer(Modifier.width(8.dp)); Text("New message")
        }
        if(!inbox && !composing) Sections(sections,selected) {selected=it}
        LazyColumn(contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
            if(inbox) {
                val chats=m["Chats"].filter { chat ->
                    val name=if(chat.optBoolean("is_group")) chat.field("group_name") else m.name(chat.other(m.user))
                    term.isEmpty() || name.contains(term,true) || chat.field("last_message").contains(term,true)
                }
                if(chats.isEmpty()) item { Text(if(term.isEmpty()) "Start your first conversation." else "No matching conversations.") }
                items(chats,key={it.id}) { chat ->
                    val person=m["people"].find {it.id==chat.other(m.user)}
                    val group=chat.optBoolean("is_group")
                    val name=if(group) chat.field("group_name") else m.name(chat.other(m.user))
                    ListItem(headlineContent={Text(name)},leadingContent={
                        if(group) Icon(Icons.Rounded.Groups,null) else Avatar(person,name,44.dp)
                    },supportingContent={Text(chat.field("last_message").ifBlank { "Start a conversation" },maxLines=1,overflow=TextOverflow.Ellipsis)},
                        modifier=Modifier.clickable { m.navigator.open("Messages",chat) })
                }
                return@LazyColumn
            }
            val rows=if(term.isNotEmpty()) results else when(section) {
                "People" -> m["people"]
                "InTown" -> m.town.publicEvents.map {it.row}
                "Buzz" -> m.ranked
                else -> m[section]
            }
            val visible=rows.filterNot { composing && it.id==m.user }
            if(loading) item {LinearProgressIndicator(Modifier.fillMaxWidth())}
            else if(failed) item {TextButton({retry++}) {Text("Search failed. Retry")}}
            else if(visible.isEmpty()) item {Text(if(term.isEmpty()) "Nothing here yet." else "No matches")}
            items(visible,key={it.id}) { row ->
                when(section) {
                    "People" -> ListItem(headlineContent={Text(row.field("name"))},supportingContent={Text("@"+row.field("username").removePrefix("@"))},
                        leadingContent={Avatar(row,row.field("name"),44.dp)},modifier=Modifier.clickable(enabled=!composing || !m.busy) {
                            if(composing) m.contactHost(row.id) else m.navigator.open("Author",row)
                        })
                    else -> SocialCard(section,row,m,m.navigator)
                }
            }
        }
    }
}
