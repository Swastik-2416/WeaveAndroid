package com.c3team21.weave

import android.content.Intent
import androidx.core.net.toUri
import androidx.core.content.edit
import androidx.compose.ui.res.stringResource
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

internal val culturalInterests=listOf("Classical Music","Folk Dance","Painting & Art","Poetry & Literature",
                                "Theater & Drama","Sculpture","Textile & Weaving","Culinary Arts")

private data class Region(val title:String,val description:String,val arts:List<String>)
private val regions=listOf(
    Region("North India","Home to classical Hindustani music, Kathak dance, Mughal architecture, and the vibrant colours of Holi and Diwali.",
        listOf("Kathak","Hindustani Classical Music","Madhubani Painting","Chikankari Embroidery")),
    Region("South India","Rich in Carnatic music, Bharatanatyam, ancient temple architecture, and classical literature.",
        listOf("Bharatanatyam","Carnatic Music","Tanjore Painting","Kanjivaram Weaving")),
    Region("East India","A cradle of literature, cinema, and spiritual thought. Bengal gave rise to Tagore's poetry and Durga Puja.",
        listOf("Baul Music","Odissi Dance","Pattachitra","Kantha Embroidery")),
    Region("West India","Known for its colourful folk art, Garba and Dandiya dances, and rich desert culture.",
        listOf("Garba","Dandiya","Warli Painting","Bandhani Textile"))
)
private val questions=mapOf(
    "How do I create a post?" to "Open Buzz and tap the pencil at the top. Write a post or add a photo, then tap Post.",
    "How do I change my language?" to "Open Settings and choose Language. Your spoken languages are listed separately in Edit profile.",
    "How do I connect with others?" to "Tap a member’s name on a post to open their profile. Choose Follow or Message.",
    "How do I delete my account?" to "Choose Delete account in Settings. Enter your password, then confirm permanent deletion."
)
private val libraries=mapOf(
    "AndroidX, Compose & Material 3" to "https://android.googlesource.com/platform/frameworks/support/+/androidx-main/LICENSE.txt",
    "Kotlin" to "https://github.com/JetBrains/kotlin/blob/master/license/LICENSE.txt",
    "Coil" to "https://github.com/coil-kt/coil/blob/main/LICENSE.txt",
    "LiveKit" to "https://github.com/livekit/client-sdk-android/blob/main/LICENSE",
    "osmdroid" to "https://github.com/osmdroid/osmdroid/blob/master/LICENSE"
)

internal val settingPages=setOf("Share profile","Language","Cultural preferences","Region","About Weave","Open source licenses","Help & support","Privacy & policies","Settings","Username","Change password","Delete account","Edit profile","My communities","Past events","Blocked users")

@Composable private fun Setting(icon:ImageVector,label:String,action:()->Unit) {
    ListItem(headlineContent={Text(ui(label))},leadingContent={Icon(icon,null,tint=colors.onSurfaceVariant)},
        trailingContent={Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight,null)},
        modifier=Modifier.clickable(onClick=action))
}

@Composable private fun Section(title:String,content:@Composable ColumnScope.()->Unit) {
    Text(ui(title),Modifier.padding(start=12.dp,bottom=8.dp),style=MaterialTheme.typography.titleSmall,color=colors.primary)
    Surface(Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.large) { Column(content=content) }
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
                    Setting(Icons.Rounded.Share,"Share profile") { nav.open("Share profile") }
                    Setting(Icons.Rounded.Palette,"Cultural preferences") { nav.open("Cultural preferences") }
                    Setting(Icons.Rounded.Translate,"Language") { nav.open("Language") }
                    Setting(Icons.Rounded.Key,"Change password") { nav.open("Change password") }
                    Setting(Icons.Rounded.Block,"Blocked users") { nav.open("Blocked users") }
                } }
                item { Section("Activity & history") {
                    Setting(Icons.Rounded.History,"Past events") { nav.open("Past events") }
                    Setting(Icons.Rounded.Groups,"My communities") { nav.open("My communities") }
                    Setting(Icons.Rounded.Bookmarks,"Saved stories") { nav.open("Saved stories") }
                } }
                item { Section("Information & support") {
                    Setting(Icons.AutoMirrored.Rounded.HelpOutline,"Help & support") { nav.open("Help & support") }
                    Setting(Icons.Rounded.PrivacyTip,"Privacy & policies") { nav.open("Privacy & policies") }
                    Setting(Icons.Rounded.Info,"About Weave") { nav.open("About Weave") }
                } }
                item { Section(stringResource(R.string.account_danger)) {
                    ListItem(headlineContent={Text(ui("Sign out"),color=colors.error)},
                        leadingContent={Icon(Icons.AutoMirrored.Rounded.Logout,null,tint=colors.error)},
                        modifier=Modifier.clickable(enabled=!m.busy) { confirm="logout" })
                    ListItem(headlineContent={Text(ui("Delete account"),color=colors.error)},
                        leadingContent={Icon(Icons.Rounded.DeleteOutline,null,tint=colors.error)},
                        modifier=Modifier.clickable(enabled=!m.busy) { nav.open("Delete account") })
                } }
            }
            "Share profile" -> item {
                val person=m["people"].find { it.id==m.user }
                val handle=person?.field("username").orEmpty().removePrefix("@")
                val name=m.name(m.user)
                Column(Modifier.fillMaxWidth().padding(vertical=20.dp),
                    horizontalAlignment=androidx.compose.ui.Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    Avatar(person,name,96.dp)
                    Text(name,style=MaterialTheme.typography.headlineSmall)
                    if(handle.isNotBlank()) androidx.compose.foundation.text.selection.SelectionContainer {
                        Text("@$handle",color=colors.onSurfaceVariant)
                    }
                    Button({
                        val text="$name (@$handle) on Weave"
                        launch(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,text),null))
                    },Modifier.fillMaxWidth(),enabled=handle.isNotBlank()) { Text(ui("Share profile")) }
                    TextButton({
                        context.getSystemService(android.content.ClipboardManager::class.java)
                            .setPrimaryClip(android.content.ClipData.newPlainText("Username","@$handle"))
                        android.widget.Toast.makeText(context,"Username copied",android.widget.Toast.LENGTH_SHORT).show()
                    },enabled=handle.isNotBlank()) {Text("Copy username")}
                }
            }
            "Language" -> item { LanguageOptions(m) }
            "Cultural preferences" -> {
                val prefs=context.getSharedPreferences("library",0)
                val key="culture:${m.user}"
                item {
                    var interests by remember(key) { mutableStateOf(prefs.getStringSet(key,emptySet()).orEmpty().toSet()) }
                    Section("Your cultural interests") {
                        FlowRow(Modifier.padding(16.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            culturalInterests.forEach { name ->
                                FilterChip(name in interests,{
                                    interests=if(name in interests) interests-name else interests+name
                                    prefs.edit { putStringSet(key,interests) }
                                },label={Text(ui(name))})
                            }
                        }
                    }
                }
                item { Section("Explore regions") {
                    regions.forEach { region -> Setting(Icons.Rounded.Explore,region.title) {
                        nav.stack.add(Page("Region",branch=region.title))
                    } }
                } }
            }
            "Region" -> {
                val region=regions.first { it.title==page.branch }
                item { Text(ui(region.description),style=MaterialTheme.typography.bodyLarge) }
                item { Section("Notable art forms") {
                    region.arts.forEach { ListItem(headlineContent={Text(it)}) }
                } }
            }
            "Help & support" -> {
                item { Section("Frequently asked questions") {
                    questions.forEach { (question,answer) ->
                        var open by rememberSaveable { mutableStateOf(false) }
                        ListItem(headlineContent={Text(ui(question))},supportingContent=if(open) {{Text(answer)}} else null,
                            trailingContent={Icon(if(open) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,null)},
                            modifier=Modifier.clickable {open=!open})
                    }
                } }
                item { Section("Contact us") {
                    Setting(Icons.Rounded.Email,"Email support") { launch(Intent(Intent.ACTION_SENDTO,"mailto:c3team21@gmail.com".toUri())) }
                    Setting(Icons.Rounded.Feedback,"Send feedback") {
                        launch(Intent(Intent.ACTION_SENDTO,"mailto:c3team21@gmail.com?subject=Weave%20Android%20feedback".toUri()))
                    }
                    androidx.compose.foundation.text.selection.SelectionContainer {
                        Text("c3team21@gmail.com",Modifier.padding(16.dp),color=colors.onSurfaceVariant)
                    }
                } }
            }
            "Privacy & policies" -> item { Section("Legal") {
                listOf("Privacy policy" to "privacy","Terms of service" to "terms","Community guidelines" to "community-guidelines").forEach { (name,path) ->
                    Setting(Icons.Rounded.Description,name) {
                        launch(Intent(Intent.ACTION_VIEW,"https://prem-kumar-dev.github.io/weave-site/$path.html".toUri()))
                    }
                }
            } }
            "About Weave" -> {
                item { Column(Modifier.fillMaxWidth(),horizontalAlignment=androidx.compose.ui.Alignment.CenterHorizontally) {
                    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(R.drawable.weave),null,Modifier.size(100.dp))
                    Text("Weave",style=MaterialTheme.typography.headlineMedium)
                    Text(ui("Celebrating Indian Culture"),color=colors.onSurfaceVariant)
                } }
                item { Section("App details") {
                    ListItem(headlineContent={Text(ui("Version"))},trailingContent={Text(BuildConfig.VERSION_NAME)})
                    ListItem(headlineContent={Text(ui("Build"))},trailingContent={Text(BuildConfig.VERSION_CODE.toString())})
                    ListItem(headlineContent={Text("Development & design")},trailingContent={Text("Team 21")})
                    Setting(Icons.Rounded.Code,"Open source licenses") { nav.open("Open source licenses") }
                } }
            }
            "Open source licenses" -> item { Section("Android libraries") {
                libraries.forEach { (title,url) ->
                    Setting(Icons.AutoMirrored.Rounded.OpenInNew,title) { launch(Intent(Intent.ACTION_VIEW,url.toUri())) }
                }
            } }
            "My communities" -> {
                item { Sections(listOf("Created","Joined"),tab) {tab=it} }
                val groups=m["Community"].filter { if(tab==0) it.field("created_by")==m.user else m.joined(it) }
                if(groups.isEmpty()) item { Text(ui(if(tab==0) "Communities you create will appear here." else "You haven’t joined any communities yet.")) }
                items(groups,key={it.id}) { CommunityCard(it,m,m.joined(it)) }
            }
            "Past events" -> {
                item { Sections(listOf("Joined","Created"),tab) { tab=it } }
                val joined=m["event_participations"].map { it.field("event_id") }.toSet()
                val events=pastEvents(m.town.events,m.user,joined,tab==1,Instant.now())
                if(events.isEmpty()) item { Text(ui(if(tab==0) "No past events joined." else "No past events created.")) }
                items(events,key={it.id}) { Event(it.row,m) }
            }
            "Blocked users" -> {
                if(m.blockedAuthors.isEmpty()) item { Text("You haven’t blocked anyone.") }
                items(m.blockedAuthors.toList(),key={it}) { id ->
                    val person=m["blockedProfiles"].find { it.id==id }
                    ListItem(headlineContent={Text(person?.field("name").orEmpty().ifBlank { "Blocked member" })},
                        supportingContent={Text(person?.field("username")?.takeIf(String::isNotBlank) ?: id.take(8))},
                        trailingContent={TextButton({confirm=id},enabled=!m.busy) { Text(ui("Unblock")) }})
                }
            }
        }
    }
    if(confirm.isNotEmpty()) {
        val logout=confirm=="logout"
        AlertDialog(onDismissRequest={confirm=""},title={Text(ui(if(logout) "Sign out of Weave?" else "Unblock this member?"))},
            text={Text(ui(if(logout) "Your drafts will stay on this device." else "You’ll see their content again."))},
            confirmButton={TextButton({
                if(logout) m.logout() else m.change("blocked_users",mapOf("blocker_id" to m.user,"blocked_id" to confirm),true)
                confirm=""
            },enabled=!m.busy) { Text(ui(if(logout) "Sign out" else "Unblock")) }},
            dismissButton={TextButton({confirm=""}) { Text(ui("Cancel")) }})
    }
}
