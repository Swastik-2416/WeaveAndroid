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
import androidx.compose.ui.window.Dialog
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import org.json.JSONObject

@Composable fun TownTools(m:WeaveModel) {
    IconButton({m.navigator.open("Liked Events")}) { Icon(Icons.Rounded.Favorite,"Liked events",tint=colors.primary) }
    IconButton({m.navigator.open("Filters")}) {
        BadgedBox(badge={if(m.townFilter!=TownFilter()) Badge()}) { Icon(Icons.Rounded.Tune,"Filters") }
    }
    IconButton({m.account("create an event") { m.navigator.open("Create Event") }}) {
        Icon(Icons.Rounded.AddBox,"Create event",tint=colors.primary)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun TownFeed(m:WeaveModel,liked:Boolean,modifier:Modifier) {
    val filter=m.townFilter
    val list=rememberLazyListState()
    val index=m.town
    val trending=remember(index,filter.origin) { index.trending(filter.origin) }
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
        if(!liked) {
            val mode=when(filter.sort) { EventSort.Relevance -> 0; EventSort.Date -> 1; else -> -1 }
            Sections(listOf("For You","Latest"),mode) {
                m.townFilter=filter.copy(sort=if(it==0) EventSort.Relevance else EventSort.Date,ascending=false)
            }
            if(mode<0 || filter.category!=null || filter.location.isNotBlank() || filter.nearby) {
                LazyRow(contentPadding=PaddingValues(horizontal=18.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    if(mode<0) item { RemoveChip("Sorted by ${filter.sort}") { m.townFilter=filter.copy(sort=EventSort.Relevance,ascending=false) } }
                    filter.category?.let { item { RemoveChip(it.label) { m.townFilter=filter.copy(category=null) } } }
                    if(filter.nearby || filter.location.isNotBlank()) item {
                        RemoveChip(if(filter.nearby) "Within 50 km" else filter.location) {
                            m.townFilter=filter.copy(location="",nearby=false,origin=null,
                                sort=if(filter.sort==EventSort.Distance) EventSort.Relevance else filter.sort)
                        }
                    }
                }
            }
        }
        PullToRefreshBox(m.busy,m::reload,Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize(),state=list,contentPadding=PaddingValues(horizontal=18.dp,vertical=10.dp),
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
                items(rows,key={it.id}) { EventCard(it,m,it.id in trending && filter.sort!=EventSort.Trending) }
            }
        }
    }
}

@Composable private fun RemoveChip(label:String,remove:()->Unit) {
    InputChip(true,remove,label={Text(label)},trailingIcon={Icon(Icons.Rounded.Close,"Remove filter",Modifier.size(16.dp))})
}

@Composable fun CategoryChoices(chosen:Culture?,choose:(Culture?)->Unit) {
    Column {
        Culture.entries.forEach { category ->
            Row(Modifier.fillMaxWidth().clickable { choose(if(category==chosen) null else category) },
                verticalAlignment=Alignment.CenterVertically) {
                RadioButton(chosen==category,null,Modifier.padding(12.dp))
                Text(category.label)
            }
        }
    }
}

@Composable fun EventFilters(m:WeaveModel,modifier:Modifier) {
    var draft by remember { mutableStateOf(m.townFilter) }
    var issue by remember { mutableStateOf("") }
    val useLocation=locate({issue=it}) {draft=draft.copy(origin=it,location="",nearby=true);issue=""}
    Column(modifier.fillMaxSize().imePadding().padding(horizontal=18.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Heading("Categories")
            CategoryChoices(draft.category) { draft=draft.copy(category=it) }
            Heading("Location")
            OutlinedTextField(draft.location,{draft=draft.copy(location=it,origin=null,nearby=false)},Modifier.fillMaxWidth(),
                singleLine=true,placeholder={Text(if(draft.nearby) "Within 50 km of you" else "City, state or venue")},
                trailingIcon={IconButton(useLocation) { Icon(Icons.Rounded.MyLocation,"Use current location") }})
            if(issue.isNotEmpty()) Text(issue,color=colors.error)
            Row(verticalAlignment=Alignment.CenterVertically) {
                Heading("Sort by")
                Spacer(Modifier.weight(1f))
                TextButton({draft=draft.copy(ascending=!draft.ascending)}) {
                    val up=draft.ascending xor (draft.sort in listOf(EventSort.Distance,EventSort.Duration))
                    Text(if(up) "Ascending ↑" else "Descending ↓")
                }
            }
            EventSort.entries.chunked(2).forEach { pair ->
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    pair.forEach { sort ->
                        FilterChip(draft.sort==sort,{draft=draft.copy(sort=sort,ascending=false)},label={Text(sort.name)},modifier=Modifier.weight(1f))
                    }
                }
            }
            if(draft.sort==EventSort.Distance && draft.origin==null)
                TextButton(useLocation) { Text("Use current location for distance") }
        }
        Row(Modifier.padding(vertical=10.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            OutlinedButton({draft=TownFilter();issue=""},Modifier.weight(1f)) {Text("Reset")}
            Button({m.townFilter=draft;m.navigator.back()},Modifier.weight(1f),
                enabled=draft.sort!=EventSort.Distance || draft.origin!=null) {Text("Apply")}
        }
    }
}

@Composable fun EventPhoto(e:TownEvent,modifier:Modifier) {
    Box(modifier.clip(RectangleShape).background(colors.surfaceVariant),contentAlignment=Alignment.Center) {
        Icon(Icons.Rounded.Photo,null,tint=colors.onSurfaceVariant)
        AsyncImage(e.image,e.title,Modifier.matchParentSize(),contentScale=ContentScale.Crop)
    }
}

@Composable fun Event(row:JSONObject,m:WeaveModel) {
    EventCard(m.town.events.find { it.id==row.id } ?: TownEvent(row),m,false)
}

@Composable fun EventCard(e:TownEvent,m:WeaveModel,trending:Boolean) {
    Surface(onClick={m.navigator.open("Event",e.row)},shape=rounded,border=BorderStroke(1.dp,colors.surfaceVariant)) {
        Column {
            Box {
                EventPhoto(e,Modifier.fillMaxWidth().height(180.dp))
                if(trending) Row(Modifier.padding(12.dp).background(Color.Black.copy(.62f),CircleShape)
                    .padding(horizontal=10.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                    Icon(Icons.Rounded.LocalFireDepartment,null,Modifier.size(16.dp),tint=Color.White)
                    Text(" Trending",fontSize=12.sp,color=Color.White,fontWeight=FontWeight.Bold)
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
                Column(Modifier.size(66.dp).background(colors.primary.copy(.10f),RoundedCornerShape(16.dp)),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                    Text(e.start?.formatTime("d") ?: "–",fontWeight=FontWeight.Black,fontSize=24.sp,color=colors.primary)
                    Text(e.start?.formatTime("MMM")?.uppercase().orEmpty(),fontSize=13.sp,fontWeight=FontWeight.Bold,color=colors.primary)
                }
            }
        }
    }
}
