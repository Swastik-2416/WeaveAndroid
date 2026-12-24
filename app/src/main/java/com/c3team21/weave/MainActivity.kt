package com.c3team21.weave

import androidx.compose.ui.semantics.*
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.*
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import org.json.JSONObject

class MainActivity: ComponentActivity() {
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            val model:WeaveModel=viewModel()
            LanguageResources(model.language) { Weave(model) }
        }
    }
}

val tabs = listOf("Home","Buzz","Community","InTown","Search")
val icons = with(Icons.Rounded) { listOf(Home,AutoStories,Forum,Map,Search) }
val rounded = RoundedCornerShape(24.dp)
data class Page(val title:String,val story:Story?=null,val row:JSONObject?=null,val branch:String?=null,val focus:Boolean=false,val shared:TownEvent?=null)
class Navigator {
    val stack = mutableStateListOf(Page("Home"))
    fun open(title:String,row:JSONObject?=null) { stack.add(Page(title,row=row)) }
    fun post(row:JSONObject,focus:Boolean=false) { stack.add(Page("Post",row=row,focus=focus)) }
    fun thread(post:JSONObject,branch:String) { stack.add(Page("Thread",row=post,branch=branch)) }
    fun book(story:Story) { stack.add(Page("Collection",branch=story.collection)) }
    fun read(story:Story) { stack.add(Page("Story",story)) }
    fun back() { if(stack.size>1) stack.removeAt(stack.lastIndex) }
    fun tab(title:String) { stack.clear(); open(title) }
}
val colors @Composable get() = MaterialTheme.colorScheme

@Composable fun Weave(m:WeaveModel=viewModel()) {
    val nav=m.navigator
    val backDispatcher=androidx.activity.compose.LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
    val route=nav.stack.last()
    val page=if(route.title in listOf("Group","About","Participants","Manage Members","Edit Community"))
        route.copy(row=m["Community"].find {it.id==route.row?.id} ?: route.row) else route
    val root=nav.stack.size==1
    val title=page.title
    val dark=isSystemInDarkTheme()
    val scheme=if(dark) darkColorScheme(
        primary=Color(0xfff4721a),onPrimary=Color(0xff0c0c0f),background=Color(0xff0c0c0f),
        surface=Color(0xff1a1825),surfaceVariant=Color(0xff251f30),onSurface=Color(0xfff5ede0),
        onSurfaceVariant=Color(0xffa89880),secondary=Color(0xff9181c5)
    ) else lightColorScheme(
        primary=Color(0xffc33a14),onPrimary=Color.White,background=Color(0xfffaf6f0),
        surface=Color.White,surfaceVariant=Color(0xfff2ebe1),onSurface=Color(0xff1a0f00),
        onSurfaceVariant=Color(0xff6b5a4a),secondary=Color(0xff2d1b69)
    )
    BackHandler(!root || title!="Home") { if(root) nav.tab("Home") else nav.back() }
    val holder=rememberSaveableStateHolder()
    MaterialTheme(colorScheme=scheme) {
        LaunchedEffect(title,m.user) {
            if(title in tabs.drop(1) && m.data.isEmpty() && !m.busy) m.reload()
        }
        if(m.accountNotice.isNotEmpty()) AlertDialog(onDismissRequest={m.accountNotice=""},
            text={Text(m.accountNotice)},confirmButton={TextButton({m.accountNotice=""}) {Text("OK")}})
        if(m.prompt.isNotEmpty()) AlertDialog(
            onDismissRequest={m.prompt=""},
            containerColor=colors.surface,
            title={Text("Sign in to ${m.prompt}")},
            text={Text("You can keep browsing public posts and discussions as a guest.")},
            confirmButton={TextButton({m.resumeCreation=when(m.prompt) {
                "create a post" -> "New post"
                "create an event" -> "Create Event"
                "create a community" -> "New Community"
                else -> null
            }; m.prompt=""; nav.open("Sign in")}) { Text(ui("Sign in")) }},
            dismissButton={TextButton({m.prompt=""}) { Text(ui("Keep browsing")) }}
        )
        if(page.story!=null) {
            key(page.story.id) {Reader(page.story,m)}
            return@MaterialTheme
        }
        Scaffold(contentColor=colors.onSurface,topBar={
            Column(Modifier.statusBarsPadding()) {
                if(title=="Messages") ChatHeader(page.row!!,m)
                else Row(Modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically) {
                    if(!root) IconButton({backDispatcher?.onBackPressed()}) { Icon(Icons.AutoMirrored.Rounded.ArrowBack,"Back") }
                    Text(when(title) {
                        "Collection" -> m.stories.firstOrNull { it.collection==page.branch }?.book ?: "Collection"
                        "Region" -> ui(page.branch.orEmpty())
                        "Author" -> ui("Profile")
                        "Group" -> page.row!!.field("name")
                        else -> ui(title)
                    },Modifier.weight(1f).padding(start=6.dp).clickable(enabled=title=="Group") { nav.open("About",page.row) },
                        fontSize=if(root) 34.sp else 21.sp,fontWeight=FontWeight.Black,maxLines=1,overflow=TextOverflow.Ellipsis)
                    if(m.user.isNotEmpty() && (title=="Profile" || title=="Author" && page.row?.id==m.user)) {
                        IconButton({nav.open("Settings")}) { Icon(Icons.Rounded.Settings,"Settings") }
                    } else if(title=="Author" && !m.blocked(page.row!!.id)) {
                        MemberMenu(page.row.id,m)
                    } else if(title=="The Folk Library") {
                        IconButton({nav.open("Saved stories")}) {Icon(Icons.Rounded.Bookmarks,"Saved stories")}
                    } else if(title=="Group") {
                        IconButton({nav.open("About",page.row)}) { Icon(Icons.Rounded.Info,"About group") }
                        IconButton({
                            if(m.joined(page.row!!)) m.openGroupChat(page.row)
                            else nav.open("About",page.row)
                        },enabled=!m.busy) { Icon(Icons.Rounded.Forum,"Group chat") }
                    } else if(title=="Post" || title=="Thread") {
                        IconButton({m.loadDiscussion(page.row!!.id)},enabled=!m.busy) { Icon(Icons.Rounded.Refresh,"Refresh comments") }
                    } else if(root) {
                        if(title=="InTown") TownTools(m)
                        else if(title=="Community") {
                            IconButton({m.account("create a community") { nav.open("New Community") }}) {
                                Icon(Icons.Rounded.EditNote,"Create community",Modifier.size(31.dp),tint=colors.primary)
                            }
                        } else if(title=="Buzz") {

                            IconButton({m.account("create a post") { nav.open("New post") }}) {
                                Icon(Icons.Rounded.EditNote,"Create post",tint=colors.primary,modifier=Modifier.size(31.dp))
                            }
                        } else {
                        IconButton({nav.open("Chats")}) { Icon(Icons.Rounded.ChatBubbleOutline,"Chats") }
                        IconButton({nav.open("Profile")},Modifier.background(colors.surfaceVariant,CircleShape)) {
                            val me=m["people"].find { it.id==m.user }
                            if(me==null) Icon(Icons.Rounded.Person,"Profile",tint=colors.primary)
                            else Box(Modifier.semantics { contentDescription="Profile" }) { Avatar(me,m.name(m.user),42.dp) }
                        }
                        }
                    }
                }
                if(m.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
                if(m.error!="") Text(m.error,Modifier.fillMaxWidth().clickable {
                    if(title in tabs.drop(1)) m.reload() else m.error=""
                }.padding(12.dp),color=colors.error)
            }
        },bottomBar={
            if(root) SlidingTabs(title,nav::tab)
        }) { inset ->
            val stateKey=m.user+":"+title+page.row?.id.orEmpty()+page.branch.orEmpty()+page.shared?.id.orEmpty()
            if(title in listOf("Username","Edit profile","Create Event","Edit Event","Start a Pod","Ask a question","New Community","Edit Community")) {
                // Keep a draft while inspecting a duplicate, discard it once the form is popped.
                DisposableEffect(page) {
                    onDispose { if(nav.stack.none { it===route }) holder.removeState(stateKey) }
                }
            }
            holder.SaveableStateProvider(stateKey) {
                if(title in listOf("The Folk Library","All Collections","Collection")) {
                    FolkLibrary(page,m,Modifier.padding(inset))
                    return@SaveableStateProvider
                }
                if(title=="Post" || title=="Thread") {
                    Discussion(page,m,Modifier.padding(inset).consumeWindowInsets(inset))
                    return@SaveableStateProvider
                }
                if(title=="InTown" || title=="Liked Events") {
                    TownFeed(m,title=="Liked Events",Modifier.padding(inset))
                    return@SaveableStateProvider
                }
                if(title=="Create Event" || title=="Edit Event") {
                    EventForm(page,m,Modifier.padding(inset).consumeWindowInsets(inset))
                    return@SaveableStateProvider
                }
                if(title=="Filters") {
                    EventFilters(m,Modifier.padding(inset).consumeWindowInsets(inset))
                    return@SaveableStateProvider
                }
                if(title=="Event") {
                    EventDetail(page.row!!,m,Modifier.padding(inset))
                    return@SaveableStateProvider
                }
                if(title=="New post" && m.user.isNotEmpty()) {
                    PostComposer(m,page,Modifier.padding(inset).consumeWindowInsets(inset))
                    return@SaveableStateProvider
                }
                if(title=="Manage Members") {
                    ManageMembers(page.row!!,m,Modifier.padding(inset))
                    return@SaveableStateProvider
                }
                if(title=="New Community" || title=="Edit Community") {
                    CommunityForm(m,Modifier.padding(inset).consumeWindowInsets(inset),page.row)
                    return@SaveableStateProvider
                }
                if(title=="Community") {
                    CommunityDirectory(m,Modifier.padding(inset))
                    return@SaveableStateProvider
                }
                if(title=="Start a Pod") {
                    CreatePod(page.row!!,m,Modifier.padding(inset).consumeWindowInsets(inset))
                    return@SaveableStateProvider
                }
                if(title=="Pod") {
                    Pods(page.row!!,m,Modifier.padding(inset),page.branch)
                    return@SaveableStateProvider
                }
                if(title=="Messages" && m.user.isNotEmpty()) {
                    ChatScreen(page.row!!,m,Modifier.padding(inset).consumeWindowInsets(inset))
                    return@SaveableStateProvider
                }
                if(title=="Group") {
                    GroupScreen(page.row!!,m,Modifier.padding(inset).consumeWindowInsets(inset))
                    return@SaveableStateProvider
                }
                if(title=="Query") {
                    QueryScreen(page.row!!,m,Modifier.padding(inset).consumeWindowInsets(inset))
                    return@SaveableStateProvider
                }
                if(title=="Ask a question") {
                    AskQuestion(page.row!!,m,Modifier.padding(inset).consumeWindowInsets(inset))
                    return@SaveableStateProvider
                }
                if(title=="About") {
                    AboutGroup(page.row!!,m,Modifier.padding(inset))
                    return@SaveableStateProvider
                }
                if(title=="Buzz") {
                    BuzzFeed(m,Modifier.padding(inset))
                    return@SaveableStateProvider
                }
                if(title=="Author" || title=="Profile" && m.user.isNotEmpty() || title in listOf("Followers","Following","People you may know")) {
                    Profile(page,m,Modifier.padding(inset))
                    return@SaveableStateProvider
                }
                if(title in settingPages && m.user.isNotEmpty()) {
                    Settings(page,m,Modifier.padding(inset).consumeWindowInsets(inset))
                    return@SaveableStateProvider
                }
                val state=rememberLazyListState()
                var search by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf("") }
                LazyColumn(Modifier.fillMaxSize().padding(inset),state,
                    contentPadding=PaddingValues(16.dp),verticalArrangement=Arrangement.spacedBy(16.dp)) {
                    when(title) {
                        "Home" -> {
                            item { Hero(m.today) { nav.read(m.today) } }
                            item { LibraryCard { nav.open("The Folk Library") } }
                            item { Heading("Upcoming Events") }
                            val joined=m.town.publicEvents.filter { m.has("event_participations","event_id",it.id) && !it.ended(java.time.Instant.now()) }.sortedBy { it.start }.map { it.row }
                            if(joined.isEmpty()) item { Action("Explore InTown") { nav.tab("InTown") } }
                            items(joined) { Event(it,m) }
                        }
                        "Search","Saved stories" -> {
                            item { OutlinedTextField(search,{search=it},Modifier.fillMaxWidth(),placeholder={Text(if(title=="Search") "Search Weave" else "Find stories or collections")},shape=CircleShape,singleLine=true) }
                            if(title=="Search" && search.isNotBlank()) {
                                tabs.slice(1..3).forEach { type ->
                                    val matches=m[type].filter { (it.field("name")+it.field("content")).contains(search,true) }
                                    if(matches.isNotEmpty()) item { Heading(type) }
                                    items(matches) { SocialCard(type,it,m,nav) }
                                }
                            }
                            val found=m.stories.filter { (title!="Saved stories" || it.title in m.saved) &&
                                (it.book+" "+it.title+" "+it.subtitle).contains(search,true) }
                            if(found.isEmpty()) item { Text("No stories found.") }
                            found.groupBy { it.book }.forEach { (book,list) ->
                                item { Heading(book) }
                                items(list) { s ->
                                    Surface(onClick={nav.read(s)},shape=rounded) {
                                        Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically) {
                                            if(s.image==null) Landscape(Modifier.size(80.dp).clip(rounded)) else AsyncImage(s.image,null,Modifier.size(80.dp).clip(RoundedCornerShape(16.dp)),contentScale=ContentScale.Crop)
                                            Column(Modifier.weight(1f).padding(12.dp)) {
                                                Text(s.title,fontWeight=FontWeight.Bold)
                                                Text(if(s.title in m.read) "Read ✓" else s.subtitle,color=colors.onSurfaceVariant,fontSize=13.sp,maxLines=2,overflow=TextOverflow.Ellipsis)
                                            }
                                            IconButton({m.save(s)}) { Icon(if(s.title in m.saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,"Bookmark",tint=colors.primary) }
                                        }
                                    }
                                }
                            }
                        }
                        "Chat members" -> items(page.row!!.strings("participant_ids")) {id ->
                            val person=m["people"].find {it.id==id}
                            Row(Modifier.fillMaxWidth().clickable(enabled=person!=null) {nav.open("Author",person)},
                                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                Avatar(person,m.name(id),42.dp)
                                Text(m.name(id))
                            }
                        }
                        "Participants" -> participants(page.row!!,m)
                        else -> social(page,m,nav)
                    }
                }
            }
        }
    }
}

@Composable fun Heading(label:String) = Text(ui(label),fontWeight=FontWeight.Bold,fontSize=22.sp)
@Composable fun Action(label:String, click:()->Unit) {
    FilledTonalButton(click,Modifier.fillMaxWidth(),colors=ButtonDefaults.filledTonalButtonColors(containerColor=colors.surfaceVariant,contentColor=colors.primary)) { Text(ui(label)) }
}
@Composable fun Hero(story:Story,featured:Boolean=true,click:()->Unit) {
    Box(Modifier.fillMaxWidth().height(260.dp).clip(rounded).background(Color(0xff2d1b69)).clickable(enabled=featured,onClick=click)) {
        if(story.image==null) Landscape(Modifier.matchParentSize()) else AsyncImage(story.image,null,Modifier.matchParentSize(),contentScale=ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(alpha=.82f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
            if(featured) Text(ui("Story of the Day"),color=Color(0xffffda88),fontWeight=FontWeight.Bold,fontSize=14.sp)
            Text(story.title,fontSize=26.sp,fontWeight=FontWeight.Black,color=Color.White)
            Text(story.subtitle,color=Color.White,fontSize=15.sp,maxLines=2)
        }
    }
}
@Composable fun LibraryCard(click:()->Unit) {
    val dark=isSystemInDarkTheme()
    val ground=if(dark) Color(0xff271912) else Color(0xffedd3a1)
    val wash=if(dark) Color(0xff120d09) else Color(0xffffedcc)
    Box(Modifier.fillMaxWidth().height(220.dp).clip(rounded).background(ground).clickable(onClick=click)) {
        Rangoli(Modifier.matchParentSize())
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(
            0f to wash, .52f to wash.copy(alpha=.96f), .76f to Color.Transparent)))
        Column(Modifier.fillMaxWidth(.65f).padding(start=20.dp).align(Alignment.CenterStart),verticalArrangement=Arrangement.spacedBy(9.dp)) {
            val ink=if(dark) Color.White else Color(0xff452510)
            Text("●  THE LIVING ARCHIVE",color=ink,fontSize=11.sp,letterSpacing=1.sp,fontWeight=FontWeight.Bold)
            Text(ui("The Folk Library"),fontSize=28.sp,lineHeight=30.sp,fontFamily=FontFamily.Serif,fontWeight=FontWeight.Bold,color=ink)
            Text(ui("Whispers of a culture, carried across generations."),fontSize=14.sp,lineHeight=18.sp,color=ink)
            Icon(Icons.AutoMirrored.Rounded.ArrowForward,null,tint=ink)
        }
    }
}
