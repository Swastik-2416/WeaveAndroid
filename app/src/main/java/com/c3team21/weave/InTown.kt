package com.c3team21.weave

import android.location.Geocoder
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import org.json.JSONObject

@Composable fun TownTools(m:WeaveModel) {
    var menu by remember { mutableStateOf(false) }
    IconButton({m.navigator.open("Liked Events")}) { Icon(Icons.Rounded.Favorite,"Liked events",tint=colors.primary) }
    Box {
        IconButton({menu=true}) {
            BadgedBox(badge={if(m.townFilter!=TownFilter()) Badge()}) { Icon(Icons.Rounded.MoreHoriz,"InTown options") }
        }
        DropdownMenu(menu,{menu=false},containerColor=colors.surface) {
            DropdownMenuItem(text={Text(ui("Create Event"))},leadingIcon={Icon(Icons.Rounded.Add,null)},onClick={
                menu=false
                m.account("create an event") { m.navigator.open("Create Event") }
            })
            DropdownMenuItem(text={Text(ui("Filters"))},leadingIcon={Icon(Icons.Rounded.Tune,null)},onClick={
                menu=false
                m.navigator.open("Filters")
            })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun TownFeed(m:WeaveModel,liked:Boolean,modifier:Modifier) {
    val filter=m.townFilter
    val list=rememberLazyListState()
    val index=m.town
    val rows=remember(index,filter,liked) {
        if(liked) index.publicEvents.filter {m.has("event_likes","event_id",it.id)}
        else index.feed(filter)
    }
    LaunchedEffect(Unit) { while(true) { m.refreshClock(); delay(60000) } }
    var previous by rememberSaveable { mutableStateOf(filter.toString()) }
    LaunchedEffect(filter) {
        if(previous!=filter.toString()) { list.scrollToItem(0); previous=filter.toString() }
    }
    Column(modifier.fillMaxSize()) {
        if(!liked && filter!=TownFilter()) {
            LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                if(filter.sort!=EventSort.Date || filter.ascending) item {
                    RemoveChip("Sorted by ${filter.sort}") {m.townFilter=filter.copy(sort=EventSort.Date,ascending=false)}
                }
                filter.type?.let { item { RemoveChip(it) {m.townFilter=filter.copy(type=null)} } }
                if(filter.location.isNotBlank() || filter.origin!=null) item {
                    RemoveChip(filter.location.ifBlank {"Current location"}) {
                        m.townFilter=filter.copy(location="",origin=null)
                    }
                }
            }
        }
        PullToRefreshBox(m.busy,m::reload,Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(),state=list,contentPadding=PaddingValues(horizontal=20.dp,vertical=10.dp),
                verticalArrangement=Arrangement.spacedBy(16.dp)) {
                if(rows.isEmpty() && !m.busy) item {
                    Column(Modifier.fillMaxWidth().padding(top=60.dp),horizontalAlignment=Alignment.CenterHorizontally,
                        verticalArrangement=Arrangement.spacedBy(12.dp)) {
                        Icon(if(liked) Icons.Rounded.FavoriteBorder else Icons.Rounded.EventBusy,null,Modifier.size(48.dp),tint=colors.primary)
                        Heading(if(liked) "No liked events yet" else "No matching events")
                        if(liked && m.user.isEmpty()) Button({m.navigator.open("Sign in")}) { Text("Sign in to see liked events") }
                        else if(!liked && filter!=TownFilter()) TextButton({m.townFilter=TownFilter()}) {Text("Reset filters")}
                        else Text(if(liked) "Tap the heart on an event to save it here." else "Check back soon or create an event.")
                    }
                }
                items(rows,key={it.id}) { EventCard(it,m) }
            }
        }
    }
}

@Composable private fun RemoveChip(label:String,remove:()->Unit) {
    InputChip(true,remove,label={Text(label)},trailingIcon={Icon(Icons.Rounded.Close,"Remove filter",Modifier.size(16.dp))})
}

@Suppress("DEPRECATION")
@Composable fun EventFilters(m:WeaveModel,modifier:Modifier) {
    var draft by remember { mutableStateOf(m.townFilter) }
    var issue by remember { mutableStateOf("") }
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    var resolving by remember { mutableStateOf(false) }
    val useLocation=locate({issue=it}) { point ->
        scope.launch {
            resolving=true
            val city=withContext(Dispatchers.IO) {
                runCatching { Geocoder(context).getFromLocation(point.lat,point.lon,1)?.firstOrNull()?.locality }.getOrNull()
            }
            draft=draft.copy(origin=point,location=city.orEmpty())
            issue=""
            resolving=false
        }
    }
    Column(modifier.fillMaxSize().imePadding().padding(horizontal=18.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Heading("Categories")
            Row(Modifier.horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                listOf("All","Music","Dance","Food","Art","Festival").forEach { label ->
                    val value=label.takeUnless { it=="All" }
                    FilterChip(draft.type==value,{draft=draft.copy(type=value)},label={Text(label)},shape=CircleShape)
                }
            }
            Heading("Location")
            OutlinedTextField(draft.location,{draft=draft.copy(location=it,origin=null,nearby=false)},Modifier.fillMaxWidth(),
                singleLine=true,placeholder={Text(if(draft.origin!=null) "Current location" else "Enter your location")},
                enabled=!resolving,trailingIcon={IconButton(useLocation,enabled=!resolving) { Icon(Icons.Rounded.MyLocation,"Use current location") }})
            if(issue.isNotEmpty()) Text(issue,color=colors.error)
            Row(verticalAlignment=Alignment.CenterVertically) {
                Heading("Sort by")
                Spacer(Modifier.weight(1f))
                TextButton({draft=draft.copy(ascending=!draft.ascending)}) {
                    val up=draft.ascending xor (draft.sort in listOf(EventSort.Distance,EventSort.Duration))
                    Text(if(up) "Ascending ↑" else "Descending ↓")
                }
            }
            listOf(EventSort.Date,EventSort.Participants,EventSort.Distance,EventSort.Duration).forEach { sort ->
                Row(Modifier.fillMaxWidth().clickable {draft=draft.copy(sort=sort)}.padding(vertical=8.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Text(sort.name,Modifier.weight(1f))
                    RadioButton(draft.sort==sort,null)
                }
            }
        }
        Row(Modifier.padding(vertical=10.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            OutlinedButton({draft=TownFilter();issue=""},Modifier.weight(1f)) {Text(ui("Reset"))}
            Button({
                val selected=draft
                scope.launch {
                    resolving=true
                    val origin=selected.origin ?: if(selected.location.isBlank()) null else withContext(Dispatchers.IO) {
                        runCatching { Geocoder(context).getFromLocationName(selected.location.trim(),1)?.firstOrNull()
                            ?.let { Place(it.latitude,it.longitude) } }.getOrNull()
                    }
                    resolving=false
                    if(m.navigator.stack.last().title=="Filters") {
                        m.townFilter=selected.copy(origin=origin)
                        m.navigator.back()
                    }
                }
            },Modifier.weight(1f),enabled=!resolving) {Text(if(resolving) "Locating…" else "Apply")}
        }
    }
}

@Composable fun EventPhoto(e:TownEvent,modifier:Modifier) {
    Box(modifier.clip(RectangleShape).background(colors.surfaceVariant),contentAlignment=Alignment.Center) {
        Icon(Icons.Rounded.Photo,null,tint=colors.onSurfaceVariant)
        if(e.image!=null) AsyncImage(e.image,e.title,Modifier.matchParentSize(),contentScale=ContentScale.Crop)
    }
}

@Composable fun Event(row:JSONObject,m:WeaveModel) {
    EventCard(m.town.events.find { it.id==row.id } ?: TownEvent(row),m)
}

@Composable fun EventCard(e:TownEvent,m:WeaveModel) {
    val owner=m.user.isNotBlank() && e.row.field("created_by")==m.user
    var menu by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    if(deleting) AlertDialog(onDismissRequest={deleting=false},title={Text(ui("Delete event?"))},
        text={Text("This will permanently delete “${e.title}”.")},
        dismissButton={TextButton({deleting=false}) {Text(ui("Cancel"))}},
        confirmButton={TextButton({
            deleting=false
            m.change("events",mapOf("id" to e.id,"created_by" to m.user),true)
        },enabled=!m.busy) {Text(ui("Delete"),color=colors.error)}})
    Surface(shape=rounded,border=BorderStroke(1.dp,colors.surfaceVariant)) {
        Column(Modifier.combinedClickable(onClick={m.navigator.open("Event",e.row)},
            onLongClick=if(owner) ({menu=true}) else null)) {
            Box {
                EventPhoto(e,Modifier.fillMaxWidth().height(180.dp))
                DropdownMenu(menu,{menu=false},containerColor=colors.surface) {
                    DropdownMenuItem(text={Text(ui("Edit Event"))},onClick={menu=false;m.navigator.open("Edit Event",e.row)})
                    DropdownMenuItem(text={Text("Delete Event",color=colors.error)},onClick={menu=false;deleting=true})
                }
            }
            Row(Modifier.fillMaxWidth().padding(16.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                    Text(e.title,fontSize=21.sp,lineHeight=25.sp,fontWeight=FontWeight.Bold)
                    Text(e.start?.formatTime("EEEE · h:mm a") ?: "Date to be confirmed",fontSize=13.sp,color=colors.onSurfaceVariant)
                    val distance=m.townFilter.origin?.let { here -> e.point?.let { here.km(it) } }
                    val suffix=distance?.let { if(it<1) " · %.0f m".format(it*1000) else " · %.1f km".format(it) }.orEmpty()
                    Text(e.row.field("location").ifBlank { e.address }+suffix,color=colors.onSurfaceVariant,fontSize=13.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                }
                Column(Modifier.size(70.dp,65.dp).background(colors.primary,RoundedCornerShape(14.dp)),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    Text(e.start?.formatTime("d") ?: "–",fontWeight=FontWeight.Black,fontSize=19.sp,color=colors.onPrimary)
                    Text(e.start?.formatTime("MMM").orEmpty(),fontSize=14.sp,fontWeight=FontWeight.Medium,color=colors.onPrimary)
                }
            }
        }
    }
}
