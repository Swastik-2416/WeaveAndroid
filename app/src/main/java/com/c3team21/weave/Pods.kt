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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay
import org.json.JSONObject
import java.time.Instant
import java.util.UUID
import androidx.compose.ui.text.style.TextAlign

private val podTypes=mapOf("physical" to "Meetup","digital" to "Digital","audioRoom" to "Audio Room","open" to "Open Call")
private val lifetimes=listOf(1,3,6,12,24,48)

data class PodDraft(val title:String,val description:String,val type:String,val category:String,val location:String,
                    val cap:Int,val hours:Int,val point:Place?) {
    val valid get()=title.isNotBlank() && title.codePointCount(0,title.length)<=100 &&
        description.codePointCount(0,description.length)<=1000 && category.codePointCount(0,category.length)<=100 &&
        (type!="physical" || location.codePointCount(0,location.length)<=300) &&
        type in podTypes && cap in 2..50 && hours in lifetimes
    fun row(user:String,group:String,now:Instant):JSONObject {
        require(valid)
        val pod=JSONObject().put("id",UUID.randomUUID().toString()).put("created_by",user).put("community_id",group)
            .put("title",title.trim()).put("pod_type",type).put("member_cap",cap)
            .put("created_at",now.toString()).put("expires_at",now.plusSeconds(hours*3600L).toString())
        if(description.isNotBlank()) pod.put("description",description.trim())
        if(category.isNotBlank()) pod.put("category",category.trim())
        if(type=="physical") {
            if(location.isNotBlank()) pod.put("location",location.trim())
            if(point!=null) pod.put("latitude",point.lat).put("longitude",point.lon)
        }
        if(type=="audioRoom") pod.put("audio_room_id",UUID.randomUUID().toString())
        return pod
    }
}

@Composable fun CreatePod(group:JSONObject,m:WeaveModel,modifier:Modifier) {
    var title by rememberSaveable {mutableStateOf("")}
    var description by rememberSaveable {mutableStateOf("")}
    var category by rememberSaveable {mutableStateOf("")}
    var type by rememberSaveable {mutableStateOf("physical")}
    var location by rememberSaveable {mutableStateOf("")}
    var lat by rememberSaveable {mutableDoubleStateOf(Double.NaN)}
    var lon by rememberSaveable {mutableDoubleStateOf(Double.NaN)}
    var map by remember {mutableStateOf(false)}
    var hours by rememberSaveable {mutableIntStateOf(3)}
    var cap by rememberSaveable {mutableIntStateOf(8)}
    val draft=PodDraft(title,description,type,category,location,cap,hours,Place.of(lat,lon))
    if(map) VenuePicker(draft.point,location,{map=false}) {point,address ->
        lat=point.lat;lon=point.lon;location=address;map=false
    }
    Column(modifier.fillMaxSize().imePadding()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text(group.field("name"),style=MaterialTheme.typography.labelLarge,color=colors.primary)
            Text("What’s the plan?",style=MaterialTheme.typography.titleLarge)
            OutlinedTextField(title,{if(it.codePointCount(0,it.length)<=100) title=it},Modifier.fillMaxWidth(),
                singleLine=true,label={Text("Pod title")},placeholder={Text("Sarojini street-food crawl")})
            OutlinedTextField(description,{if(it.codePointCount(0,it.length)<=1000) description=it},Modifier.fillMaxWidth(),
                label={Text(ui("Add a detail (optional)"))},maxLines=3)
            OutlinedTextField(category,{if(it.codePointCount(0,it.length)<=100) category=it},Modifier.fillMaxWidth(),
                label={Text(ui("Category"))},singleLine=true,placeholder={Text("Street Food, Music…")})
            Heading("Type")
            podTypes.entries.chunked(2).forEach {pair ->
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    pair.forEach { (key,label) -> FilterChip(type==key,{type=key},{Text(label)},Modifier.weight(1f)) }
                }
            }
            if(type=="physical") OutlinedTextField(location,{location=it;lat=Double.NaN;lon=Double.NaN},Modifier.fillMaxWidth(),
                label={Text(ui("Where are you meeting?"))},isError=location.codePointCount(0,location.length)>300,
                trailingIcon={IconButton({map=true}) {Icon(Icons.Rounded.Place,"Pick location")}})
            if(type=="audioRoom") Text("Members can listen and request to speak. Your microphone starts off.")
            Heading("Lifespan")
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                lifetimes.forEach {h -> FilterChip(hours==h,{hours=h},{Text("${h}h")},shape=CircleShape)}
            }
            Text("Dissolves "+Instant.now().plusSeconds(hours*3600L).formatTime("EEE, h:mm a"),color=colors.primary)
            Heading("How many can join?")
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("$cap members",Modifier.weight(1f))
                IconButton({cap--},enabled=cap>2) {Icon(Icons.Rounded.Remove,"Decrease capacity")}
                IconButton({cap++},enabled=cap<50) {Icon(Icons.Rounded.Add,"Increase capacity")}
            }
        }
        if(type=="physical" && location.codePointCount(0,location.length)>300)
            Text("Shorten the meeting place to 300 characters.",Modifier.padding(horizontal=16.dp),color=colors.error)
        Button({m.launchPod(group,draft)},Modifier.fillMaxWidth().padding(16.dp),enabled=draft.valid && !m.busy) {Text(ui("Launch Pod"))}
    }
}

internal fun podRoster(pod:JSONObject,rows:List<JSONObject>)=
    (listOf(pod.field("created_by"))+rows.filter {it.field("pod_id")==pod.id}
        .map {it.field("user_id")}).filter(String::isNotBlank).distinct()

internal fun JSONObject.place()=Place.of(optDouble("latitude"),optDouble("longitude"))
internal fun JSONObject.expiry()=field("expires_at").instant() ?: Instant.EPOCH

@Composable private fun Countdown(pod:JSONObject,now:Instant,large:Boolean=false) {
    val seconds=(pod.expiry().epochSecond-now.epochSecond).coerceAtLeast(0)
    val total=pod.expiry().epochSecond-(pod.field("created_at").instant() ?: now).epochSecond
    val time=when {
        seconds>=3600 -> "${seconds/3600}h ${seconds/60%60}m"
        seconds>=300 -> "${seconds/60}m"
        else -> "${seconds/60}m ${seconds%60}s"
    }
    Box(Modifier.size(if(large) 106.dp else 76.dp),contentAlignment=Alignment.Center) {
        CircularProgressIndicator({(seconds.toFloat()/total.coerceAtLeast(1)).coerceIn(0f,1f)},Modifier.fillMaxSize(),
            color=if(seconds<900) colors.error else colors.primary,trackColor=colors.surfaceVariant)
        Text(time,fontSize=if(large) 15.sp else 11.sp,fontWeight=FontWeight.Bold)
    }
}

@Composable fun Pods(group:JSONObject,m:WeaveModel,modifier:Modifier=Modifier,room:String?=null) {
    var mode by rememberSaveable {mutableIntStateOf(0)}
    var category by rememberSaveable {mutableStateOf("")}
    var now by remember {mutableStateOf(Instant.now())}
    var retry by remember {mutableIntStateOf(0)}
    var issue by remember {mutableStateOf(false)}
    var loaded by remember {mutableStateOf(false)}
    LaunchedEffect(group.id,m.user,retry,m.podRevision) {
        while(m.user.isNotBlank()) {
            runCatching {m.loadPods(group.id)}.onSuccess {loaded=true;issue=false}.onFailure {issue=true}
            delay(6000)
        }
    }
    LaunchedEffect(Unit) {while(true) {now=Instant.now();delay(1000)}}
    val all=m.pods.filter {it.field("community_id")==group.id && it.expiry()>now}
    val joined=m.joined(group)
    Column(modifier.fillMaxSize()) {
        if(issue) TextButton({retry++}) {Text("Couldn’t load Pods. Retry")}
        if(room!=null) {
            val current=all.find {it.id==room}
            if(current!=null) PodRoom(current,m,now,joined)
            else if(loaded) Text("This Pod has dissolved.",Modifier.padding(24.dp))
            else if(!issue) LinearProgressIndicator(Modifier.fillMaxWidth())
            return@Column
        }
        if(m.user.isBlank()) {
            Text("Sign in to view live Pods.",Modifier.padding(20.dp))
            Action("Sign in") {m.navigator.open("Sign in")}
            return@Column
        }
        Sections(listOf("Feed","Map"),mode) {mode=it}
        val tags=all.map {it.field("category")}.filter(String::isNotBlank).distinct().sorted()
        LaunchedEffect(tags) {if(category !in tags) category=""}
        if(tags.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal=16.dp),
            horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            (listOf("")+tags).forEach {tag -> FilterChip(category==tag,{category=tag},{Text(tag.ifEmpty {"All"})}) }
        }
        val rows=all.filter {category !in tags || it.field("category")==category}
        val pinned=rows.filter {it.place()!=null}
        val open:(JSONObject)->Unit={m.navigator.stack.add(Page("Pod",row=group,branch=it.id))}
        LazyColumn(Modifier.weight(1f).fillMaxWidth(),contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            if(!loaded && !issue) item {LinearProgressIndicator(Modifier.fillMaxWidth())}
            if(mode==1 && pinned.isNotEmpty()) item {PodMap(pinned,open)}
            if(loaded && mode==1 && pinned.isEmpty()) item {Heading("No pinned meetups yet")}
            if(loaded && mode==0 && rows.isEmpty()) item {
                Heading("No live Pods here yet")
                Text(ui("Be the first to start one — it lasts up to 48h."),color=colors.onSurfaceVariant)
            }
            items(if(mode==1) pinned else rows,key={it.id}) {pod ->
                Surface(onClick={open(pod)},shape=rounded) {
                    Row(Modifier.padding(16.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                        Countdown(pod,now)
                        val users=m.podUsers(pod)
                        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
                            val label=if(pod.field("pod_type")=="audioRoom") "Live audio"
                                else pod.field("category").ifBlank {podTypes[pod.field("pod_type")].orEmpty()}
                            val role=when(m.user) {pod.field("created_by")->"Host";in users->"Joined";else->null}
                            Text(listOfNotNull(label,role).joinToString(" · "),style=MaterialTheme.typography.labelLarge,color=colors.primary)
                            Text(pod.field("title"),style=MaterialTheme.typography.titleMedium)
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Row(horizontalArrangement=Arrangement.spacedBy((-5).dp)) {
                                    users.take(3).forEach {id->Avatar(m["people"].find {it.id==id},m.name(id),24.dp)}
                                }
                                Text(if(users.size>=pod.getInt("member_cap")) "Full" else "${users.size}/${pod.getInt("member_cap")}",
                                    Modifier.padding(start=8.dp),style=MaterialTheme.typography.bodySmall)
                            }
                        }
                        Icon(Icons.Rounded.ChevronRight,null,tint=colors.onSurfaceVariant)
                    }
                }
            }
        }
        Button({m.navigator.open(if(joined) "Start a Pod" else "About",group)},Modifier.fillMaxWidth().padding(16.dp)) {
            Text(if(joined) "Start a Pod" else "Join to start a Pod")
        }
    }
}

@Composable private fun PodRoom(pod:JSONObject,m:WeaveModel,now:Instant,joined:Boolean) {
    val host=pod.field("created_by")
    val mine=m.user==host
    val users=m.podUsers(pod)
    val member=m.user in users
    val full=users.size>=pod.getInt("member_cap")
    var remove by remember {mutableStateOf("")}
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(18.dp),verticalArrangement=Arrangement.spacedBy(14.dp)) {
            Column(Modifier.fillMaxWidth(),horizontalAlignment=Alignment.CenterHorizontally,
                verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Countdown(pod,now,true)
                Text("until this Pod dissolves",style=MaterialTheme.typography.bodySmall,color=colors.onSurfaceVariant)
                Text(listOfNotNull(podTypes[pod.field("pod_type")],pod.field("category").ifBlank {null}).joinToString(" · "),
                    style=MaterialTheme.typography.labelLarge,color=colors.primary)
                Text(pod.field("title"),style=MaterialTheme.typography.headlineSmall,textAlign=TextAlign.Center)
                Text(if(mine) "Hosted by you" else "Hosted by "+m.name(host)+if(member) " · Joined" else "",
                    style=MaterialTheme.typography.bodyMedium,color=colors.onSurfaceVariant)
            }
            if(pod.field("description").isNotEmpty()) Panel {
                Text(ui("The plan"),style=MaterialTheme.typography.titleSmall)
                Text(pod.field("description"),Modifier.fillMaxWidth(),style=MaterialTheme.typography.bodyLarge)
            }
            if(pod.field("location").isNotEmpty()) Text(pod.field("location"))
            pod.place()?.let {VenuePreview(it)}
            if(pod.field("pod_type")=="audioRoom" && member) AudioRoom(pod,m,mine)
            Text("Members  ${users.size}/${pod.getInt("member_cap")}",style=MaterialTheme.typography.titleMedium)
            users.forEach {id ->
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Avatar(m["people"].find {it.id==id},m.name(id),42.dp)
                    Text(m.name(id),Modifier.weight(1f))
                    if(id==host) Text(ui("Host"),color=colors.primary)
                    else if(mine) TextButton({remove=id}) {Text(ui("Remove"),color=colors.error)}
                }
            }
        }
        Button({when {
            mine -> remove=host
            member -> m.podAction(pod,"leave",m.user)
            !joined -> m.navigator.open("About",m.navigator.stack.last().row)
            else -> m.podAction(pod,"join")
        }},Modifier.fillMaxWidth().padding(16.dp),enabled=!m.busy && (member || !full)) {
            Text(when {mine->"End Pod";member->"Leave Pod";full->"Pod is full";!joined->"Join community first";else->"Join Pod"})
        }
    }
    if(remove.isNotBlank()) AlertDialog(onDismissRequest={remove=""},title={Text(if(remove==host) "End this Pod for everyone?" else "Remove ${m.name(remove)}?")},
        dismissButton={TextButton({remove=""}) {Text(ui("Cancel"))}},confirmButton={TextButton({
            if(remove==host) m.podAction(pod,"end") else m.podAction(pod,"remove",remove)
            remove=""
        },enabled=!m.busy) {Text(ui("Confirm"),color=colors.error)}})
}
