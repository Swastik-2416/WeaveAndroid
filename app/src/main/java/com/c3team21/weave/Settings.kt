package com.c3team21.weave

import android.content.Intent
import androidx.core.net.toUri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import java.time.Instant

internal val settingPages=setOf("Settings","Username","Change password","Delete account","Edit profile","My communities","Past events","Blocked users")

@Composable private fun Setting(icon:ImageVector,label:String,action:()->Unit) {
    ListItem(headlineContent={Text(label)},leadingContent={Icon(icon,null,tint=colors.onSurfaceVariant)},
        trailingContent={Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight,null)},
        modifier=Modifier.clickable(onClick=action))
}

@Composable private fun Section(title:String,content:@Composable ColumnScope.()->Unit) {
    Text(title,Modifier.padding(start=12.dp,bottom=8.dp),style=MaterialTheme.typography.titleSmall,color=colors.primary)
    Surface(shape=MaterialTheme.shapes.large) { Column(content=content) }
}

@Composable fun Settings(page:Page,m:WeaveModel,modifier:Modifier) {
    if(page.title=="Username") return Username(page,m,modifier)
    if(page.title=="Change password" || page.title=="Delete account") return Security(page,m,modifier)
    if(page.title=="Edit profile") return EditProfile(page,m,modifier)
    val nav=m.navigator
    val context=LocalContext.current
    var confirm by remember { mutableStateOf("") }
    var tab by rememberSaveable { mutableIntStateOf(0) }
    fun launch(intent:Intent) {
        try { context.startActivity(intent) }
        catch(e:android.content.ActivityNotFoundException) { m.error="No installed app can open this link." }
    }
    LazyColumn(modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),
        verticalArrangement=Arrangement.spacedBy(20.dp)) {
        when(page.title) {
            "Settings" -> {
                item { Section("Account & profile") {
                    Setting(Icons.Rounded.Edit,"Edit profile") { nav.open("Edit profile") }
                    Setting(Icons.Rounded.Share,"Share profile") {
                        val handle=m["people"].find { it.id==m.user }?.field("username").orEmpty().removePrefix("@")
                        val text=m.name(m.user)+(if(handle.isBlank()) "" else " (@$handle)")+" on Weave"
                        launch(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text),null))
                    }
                    Setting(Icons.Rounded.Key,"Change password") { nav.open("Change password") }
                    Setting(Icons.Rounded.Block,"Blocked users") { nav.open("Blocked users") }
                } }
                item { Section("Activity & history") {
                    Setting(Icons.Rounded.History,"Past events") { nav.open("Past events") }
                    Setting(Icons.Rounded.Groups,"My communities") { nav.open("My communities") }
                    Setting(Icons.Rounded.Bookmarks,"Saved stories") { nav.open("Saved stories") }
                } }
                item { Section("Information & support") {
                    Setting(Icons.Rounded.Email,"Email support") { launch(Intent(Intent.ACTION_SENDTO,"mailto:c3team21@gmail.com".toUri())) }
                    Setting(Icons.Rounded.PrivacyTip,"Privacy policy") {
                        launch(Intent(Intent.ACTION_VIEW,"https://prem-kumar-dev.github.io/weave-site/privacy.html".toUri()))
                    }
                    Setting(Icons.Rounded.Description,"Terms of service") {
                        launch(Intent(Intent.ACTION_VIEW,"https://prem-kumar-dev.github.io/weave-site/terms.html".toUri()))
                    }
                } }
                item {
                    OutlinedButton({confirm="logout"},Modifier.fillMaxWidth(),enabled=!m.busy) { Text("Sign out",color=colors.error) }
                    TextButton({nav.open("Delete account")},Modifier.fillMaxWidth()) {Text("Delete account",color=colors.error)}
                    Text("Weave "+BuildConfig.VERSION_NAME,Modifier.padding(12.dp),style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                }
            }
            "My communities" -> {
                val groups=m["Community"].filter(m::joined)
                if(groups.isEmpty()) item { Text("You haven’t joined any communities yet.") }
                items(groups,key={it.id}) { CommunityCard(it,m,true) }
            }
            "Past events" -> {
                item { Sections(listOf("Joined","Created"),tab) { tab=it } }
                val joined=m["event_participations"].map { it.field("event_id") }.toSet()
                val events=pastEvents(m.town.events,m.user,joined,tab==1,Instant.now())
                if(events.isEmpty()) item { Text(if(tab==0) "No past events joined." else "No past events created.") }
                items(events,key={it.id}) { Event(it.row,m) }
            }
            "Blocked users" -> {
                if(m.blockedAuthors.isEmpty()) item { Text("You haven’t blocked anyone.") }
                items(m.blockedAuthors.toList(),key={it}) { id ->
                    val person=m["blockedProfiles"].find { it.id==id }
                    ListItem(headlineContent={Text(person?.field("name").orEmpty().ifBlank { "Blocked member" })},
                        supportingContent={Text(person?.field("username")?.takeIf(String::isNotBlank) ?: id.take(8))},
                        trailingContent={TextButton({confirm=id},enabled=!m.busy) { Text("Unblock") }})
                }
            }
        }
    }
    if(confirm.isNotEmpty()) {
        val logout=confirm=="logout"
        AlertDialog(onDismissRequest={confirm=""},title={Text(if(logout) "Sign out of Weave?" else "Unblock this member?")},
            text={Text(if(logout) "Your drafts will stay on this device." else "You’ll see their content again.")},
            confirmButton={TextButton({
                if(logout) m.logout() else m.change("blocked_users",mapOf("blocker_id" to m.user,"blocked_id" to confirm),true)
                confirm=""
            },enabled=!m.busy) { Text(if(logout) "Sign out" else "Unblock") }},
            dismissButton={TextButton({confirm=""}) { Text("Cancel") }})
    }
}
