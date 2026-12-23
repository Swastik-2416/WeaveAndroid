package com.c3team21.weave

import android.content.Intent
import android.net.Uri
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import org.json.JSONObject
import java.time.Instant

@Composable fun EventDetail(row:JSONObject,m:WeaveModel,modifier:Modifier) {
    val e=m.town.events.firstOrNull { it.id==row.id } ?: TownEvent(row)
    val context=LocalContext.current
    val host=e.row.field("created_by")
    val owner=host==m.user
    val liked=m.has("event_likes","event_id",e.id)
    val joined=m.has("event_participations","event_id",e.id)
    val endorsed=m.has("event_endorsements","event_id",e.id)
    var overlay by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    val ids=mapOf("event_id" to e.id,"user_id" to m.user)
    val nearby=locate({m.error=it}) { position ->
        if(e.point!=null && position.km(e.point)<=1.0) m.change("event_endorsements",ids)
        else m.error="Endorsements are available within 1 km of the event."
    }
    Column(modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f)) {
            item {
                Box {
                    EventPhoto(e,Modifier.fillMaxWidth().height(314.dp).clickable {overlay="image"})
                    Column(Modifier.align(Alignment.TopEnd).padding(10.dp)) {
                        FilledTonalIconButton({ m.account("like this event") { m.change("event_likes",ids,liked) } },enabled=!m.busy) {
                            Icon(if(liked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,"Like event",tint=colors.primary)
                        }
                        FilledTonalIconButton({menu=true}) { Icon(Icons.Rounded.MoreHoriz,"Event options") }
                        DropdownMenu(menu,{menu=false},containerColor=colors.surface) {
                            DropdownMenuItem(text={Text("Share event")},onClick={menu=false;m.account("share this event"){overlay="share"}})
                            if(joined && !owner) DropdownMenuItem(text={Text("Leave event")},onClick={menu=false;overlay="leave"})
                            if(owner) {
                                DropdownMenuItem(text={Text("Edit event")},onClick={menu=false;m.navigator.open("Edit Event",e.row)})
                                DropdownMenuItem(text={Text("Delete event",color=colors.error)},onClick={menu=false;overlay="delete"})
                            } else DropdownMenuItem(text={Text("Report event")},onClick={menu=false;m.account("report this event"){overlay="report"}})
                        }
                    }
                }
            }
            item {
                Column(Modifier.padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
                    Tags((listOfNotNull(e.category?.label)+e.row.field("event_tags").split(',').map {it.trim()}).filter { it.isNotEmpty() }.distinct())
                    Text(e.title,fontWeight=FontWeight.Bold,fontSize=28.sp,lineHeight=32.sp)
                    val description=e.row.field("description")
                    if(description.isNotEmpty()) {
                        Text(description,maxLines=if(expanded) Int.MAX_VALUE else 4,overflow=TextOverflow.Ellipsis,lineHeight=23.sp)
                        if(description.length>120) Text(if(expanded) "Read less" else "Read more",
                            Modifier.clickable {expanded=!expanded},color=colors.primary,fontWeight=FontWeight.SemiBold)
                    }
                    Surface(shape=rounded) {
                        Row(Modifier.fillMaxWidth().padding(14.dp),verticalAlignment=Alignment.CenterVertically,
                            horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            val person=m["people"].find { it.id==host }
                            Avatar(person,m.name(host),46.dp) { if(person!=null) m.navigator.open("Author",person) }
                            Column(Modifier.weight(1f)) {
                                Text("Listed by",color=colors.onSurfaceVariant,fontSize=12.sp)
                                Text(m.name(host),fontWeight=FontWeight.Bold)
                            }
                            if(!owner) IconButton({m.account("message the organizer") { m.contactHost(host) }}) {
                                Icon(Icons.Rounded.ChatBubbleOutline,"Message organizer",tint=colors.primary)
                            }
                        }
                    }
                    Heading("About this Event")
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        val stats=listOf(Icons.Rounded.CalendarMonth to e.start?.formatTime("d MMM yyyy"),
                            Icons.Rounded.Schedule to e.start?.formatTime("h:mm a"),
                            Icons.Rounded.HourglassTop to e.row.field("event_duration").ifBlank { null })
                        stats.forEach { (icon,value) -> if(value!=null) {
                            Column(Modifier.weight(1f).background(colors.surface,RoundedCornerShape(16.dp)).padding(vertical=12.dp),
                                horizontalAlignment=Alignment.CenterHorizontally) {
                                Icon(icon,null,tint=colors.primary)
                                Text(value,fontWeight=FontWeight.Medium,fontSize=12.sp)
                            }
                        } }
                    }
                    e.point?.let { VenuePreview(it) }
                    if(e.address.isNotBlank() || e.point!=null) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Place,null,tint=colors.primary)
                            Text(e.address.ifBlank { "Event location" },Modifier.weight(1f).padding(start=8.dp))
                        }
                        Action("Open in Maps") {
                            val query=e.point?.let { "${it.lat},${it.lon} (${e.title})" } ?: e.address
                            val uri=Uri.encode(query)
                            runCatching {context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("geo:0,0?q=$uri")))}
                                .recoverCatching {context.startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.google.com/maps/search/?api=1&query=$uri")))}
                                .onFailure {m.error="No map application available."}
                        }
                    }
                    Text("${e.going} going  ·  ${e.likes} likes",color=colors.onSurfaceVariant)
                    if(e.point!=null || endorsed) OutlinedButton({
                        m.account("endorse this event") { if(endorsed) m.change("event_endorsements",ids,true) else nearby() }
                    },Modifier.fillMaxWidth(),enabled=!m.busy) {
                        Icon(Icons.Rounded.Verified,null)
                        Text(if(endorsed) "  Endorsed (${e.endorsements})" else "  Endorse this event (${e.endorsements})")
                    }
                }
            }
            val similar=m.town.publicEvents.filter(e::related).sortedByDescending { m.town.score(it,m.townFilter.origin) }.take(6)
            if(similar.isNotEmpty()) item {
                Text("Similar Events",Modifier.padding(horizontal=18.dp),fontWeight=FontWeight.Bold,fontSize=21.sp)
                LazyRow(contentPadding=PaddingValues(16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    items(similar,key={it.id}) { other ->
                        Surface(onClick={m.navigator.open("Event",other.row)},shape=rounded) {
                            Column(Modifier.width(218.dp)) {
                                EventPhoto(other,Modifier.fillMaxWidth().height(116.dp))
                                Text(other.title,Modifier.padding(12.dp),fontWeight=FontWeight.Bold,maxLines=2,overflow=TextOverflow.Ellipsis)
                                Text(other.start?.formatTime("d MMM · h:mm a").orEmpty(),Modifier.padding(start=12.dp,bottom=12.dp),fontSize=13.sp)
                            }
                        }
                    }
                }
            }
        }
        Button({m.account("join this event") {
            m.change("event_participations",ids+("status" to "going")) {
                if(m["community_memberships"].isNotEmpty()) overlay="suggest"
            }
        }},Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=10.dp),enabled=!joined && !e.ended(Instant.now()) && !m.busy) {
            Text(when { e.ended(Instant.now()) -> "Event ended"; joined -> "Going ✓"; else -> "Join Event" })
        }
    }
    when(overlay) {
        "image" -> Dialog({overlay=""},properties=DialogProperties(usePlatformDefaultWidth=false)) {
            AsyncImage(e.image,"Close photo",Modifier.fillMaxSize().background(Color.Black).clickable {overlay=""})
        }
        "leave","delete" -> AlertDialog(onDismissRequest={overlay=""},title={Text(if(overlay=="leave") "Leave this event?" else "Delete this event?")},
            dismissButton={TextButton({overlay=""}) { Text("Cancel") }},
            confirmButton={TextButton({
                if(overlay=="leave") m.change("event_participations",ids,true)
                else m.change("events",mapOf("id" to e.id,"created_by" to m.user),true) {
                    if(m.navigator.stack.last().row?.id==e.id) m.navigator.back()
                }
                overlay=""
            }) {Text("Confirm")}})
        "share","suggest" -> {
            val groups=m["Community"].filter {m.joined(it) && (e.public || it.id==e.row.field("community_id"))}
                .sortedByDescending { g -> g.strings("categories").any { Culture.parse(it)==e.category } }
            fun share(group:JSONObject?) { overlay="";m.navigator.stack.add(Page("New post",row=group,shared=e)) }
            AlertDialog(onDismissRequest={overlay=""},containerColor=colors.surface,title={Text(if(overlay=="suggest") "You're in!" else "Share Event")},
                text={Column(Modifier.verticalScroll(rememberScrollState())) {
                    if(e.public) Action("Share to Buzz") {share(null)}
                    groups.forEach { group -> TextButton({share(group)}) {Text("Share with "+group.field("name"))} }
                }},confirmButton={TextButton({overlay=""}) { Text("Not now") }})
        }
        "report" -> EventReport(e,m) {overlay=""}
    }
}

@Composable private fun EventReport(event:TownEvent,m:WeaveModel,dismiss:()->Unit) {
    val reasons=mapOf("spam" to "Spam","misleading_fake" to "Misleading or fake","inappropriate_content" to "Inappropriate content",
        "harassment" to "Harassment","safety_concern" to "Safety concern","other" to "Other")
    var reason by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    AlertDialog(onDismissRequest=dismiss,title={Text("Report event")},containerColor=colors.surface,
        text={Column(Modifier.verticalScroll(rememberScrollState())) {
            reasons.forEach { (key,label) -> Row(Modifier.fillMaxWidth().clickable { reason=key },verticalAlignment=Alignment.CenterVertically) {
                RadioButton(reason==key,{reason=key});Text(label)
            } }
            OutlinedTextField(details,{if(it.length<=1000) details=it},label={Text("Additional details")})
        }},dismissButton={TextButton(dismiss){Text("Cancel")}},confirmButton={TextButton({
            m.change("event_reports",mapOf("event_id" to event.id,"reporter_id" to m.user,"reason" to reason,"details" to details))
            dismiss()
        },enabled=reason.isNotEmpty() && !m.busy){Text("Submit report")}})
}
