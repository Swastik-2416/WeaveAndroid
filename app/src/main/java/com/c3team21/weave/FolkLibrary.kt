package com.c3team21.weave

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage

val ink=Color(0xff332417)
val gold=Color(0xffbc9142)
val paper=Color(0xfffaf2e0)
val serif=FontFamily.Serif

@Composable fun Seal(number:Int,modifier:Modifier=Modifier) {
    Box(modifier.size(36.dp).shadow(3.dp,CircleShape).background(
        Brush.radialGradient(listOf(Color(0xffae312f),Color(0xff711215))),CircleShape)
        .padding(3.dp).border(1.dp,Color(0xffde8073),CircleShape),contentAlignment=Alignment.Center) {
        Text("$number",color=paper,fontFamily=serif,fontWeight=FontWeight.Bold,fontSize=14.sp)
    }
}

@Composable private fun Banner(first:Story,count:Int,hero:Boolean=false,click:(()->Unit)?=null) {
    Box(Modifier.fillMaxWidth().height(if(hero) 236.dp else 180.dp).clip(RoundedCornerShape(18.dp))
        .background(ink).then(if(click==null) Modifier else Modifier.clickable(onClick=click))) {
        AsyncImage(first.cover,null,Modifier.matchParentSize(),contentScale=ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(.85f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(18.dp)) {
            Text(first.book,color=Color.White,fontFamily=serif,fontWeight=FontWeight.Bold,
                fontSize=if(hero) 28.sp else 21.sp,lineHeight=30.sp)
            Row(verticalAlignment=Alignment.CenterVertically) {
                Text("$count stories",color=paper,fontFamily=serif,modifier=Modifier.weight(1f))
                if(hero) Text("Begin here  ›",Modifier.background(paper,CircleShape).padding(12.dp,7.dp),color=ink,fontWeight=FontWeight.Bold)
            }
        }
    }
}

@Composable private fun Chapter(story:Story,m:WeaveModel) {
    Surface(onClick={m.navigator.read(story)},shape=RoundedCornerShape(18.dp),color=paper,contentColor=ink,
        shadowElevation=3.dp,border=BorderStroke(1.dp,gold.copy(.45f))) {
        Column(Modifier.padding(12.dp),horizontalAlignment=Alignment.CenterHorizontally) {
            Box {
                AsyncImage(story.image,null,Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(14.dp)),
                    contentScale=ContentScale.Crop)
                Seal(story.chapter,Modifier.align(Alignment.TopEnd).offset(8.dp,(-8).dp))
            }
            Text(story.title,Modifier.padding(top=10.dp),fontFamily=serif,fontWeight=FontWeight.Bold,textAlign=TextAlign.Center,
                fontSize=15.sp,lineHeight=19.sp,minLines=2,maxLines=2,overflow=TextOverflow.Ellipsis)
            Text(if(story.title in m.read) "Read ✓" else story.subtitle,fontFamily=serif,fontStyle=FontStyle.Italic,
                color=Color(0xff665238),fontSize=12.sp,maxLines=1,overflow=TextOverflow.Ellipsis)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun FolkLibrary(page:Page,m:WeaveModel,modifier:Modifier) {
    val books=remember(m.stories) {m.stories.groupBy { it.collection }.values.toList()}
    val bg=if(isSystemInDarkTheme()) Color(0xff17120f) else Color(0xfff8f5ed)
    val space=Arrangement.spacedBy(14.dp)
    val nav=m.navigator
    if(page.title=="Collection") {
        val chapters=books.find {it.first().collection==page.branch}
        if(chapters==null) { Text("Collection unavailable",modifier.padding(20.dp)); return }
        LazyVerticalGrid(GridCells.Fixed(2),modifier.fillMaxSize().background(bg),contentPadding=PaddingValues(16.dp),
            verticalArrangement=space,horizontalArrangement=space) {
            item(span={GridItemSpan(2)}) { Banner(chapters.first(),chapters.size) }
            item(span={GridItemSpan(2)}) {
                Row(Modifier.padding(horizontal=38.dp),verticalAlignment=Alignment.CenterVertically) {
                    HorizontalDivider(Modifier.weight(1f),color=gold)
                    Text("  ❦  ",color=gold)
                    HorizontalDivider(Modifier.weight(1f),color=gold)
                }
            }
            items(chapters,key={it.id}) {Chapter(it,m)}
        }
        return
    }
    val viewer=m["viewer"].firstOrNull()
    val region=viewer?.field("state").orEmpty().trim().lowercase().replace("west bengal","bengal")
    val language=viewer?.field("language").orEmpty()
    val hero=books.find {region.isNotEmpty() && (it.first().region.contains(region,true) || it.first().book.contains(region,true))}
        ?: books.find {language.isNotBlank() && it.first().language==language}
        ?: books.find {it.first().book=="Akbar and Birbal"} ?: books.first()
    var search by rememberSaveable {mutableStateOf("")}
    val all=page.title=="All Collections"
    LaunchedEffect(Unit) { if(!all) m.refreshLibrary() }
    PullToRefreshBox(m.libraryLoading,m::refreshLibrary,modifier.fillMaxSize().background(bg)) {
        LazyColumn(Modifier.fillMaxSize(),contentPadding=PaddingValues(16.dp),verticalArrangement=space) {
            if(m.libraryOffline) item {TextButton(m::refreshLibrary) {Text("Showing offline library · Retry")}}
            if(all) {
                item {OutlinedTextField(search,{search=it},Modifier.fillMaxWidth(),singleLine=true,
                    label={Text("Find a book or story")},leadingIcon={Icon(Icons.Rounded.Search,null)})}
                val matches=books.filter {book -> book.any {("${it.book} ${it.title} ${it.subtitle}").contains(search.trim(),true)}}
                if(matches.isEmpty()) item {Text("No matching books")}
                items(matches) {book -> Banner(book.first(),book.size) {nav.book(book.first())}}
            } else {
                item { Banner(hero.first(),hero.size,true) {nav.book(hero.first())} }
                val resume=m.stories.filter {m.progress(it) in 0.00001f..<0.98f}.sortedByDescending {m.lastRead(it)}
                if(resume.isNotEmpty()) item {
                    Text(ui("Continue"),fontFamily=serif,fontWeight=FontWeight.Bold,fontSize=21.sp)
                    LazyRow(horizontalArrangement=space,contentPadding=PaddingValues(vertical=8.dp)) {
                        items(resume) {story ->
                            Column(Modifier.width(162.dp).clickable {nav.read(story)}) {
                                AsyncImage(story.image,null,Modifier.fillMaxWidth().height(94.dp).clip(rounded),contentScale=ContentScale.Crop)
                                Text(story.title,fontFamily=serif,maxLines=2,overflow=TextOverflow.Ellipsis)
                                LinearProgressIndicator({m.progress(story)},Modifier.fillMaxWidth(),color=gold)
                                Text("${(100*m.progress(story)).toInt()}%",fontSize=12.sp)
                            }
                        }
                    }
                }
                item {
                    Row(verticalAlignment=Alignment.CenterVertically) {
                        Text("Wander",Modifier.weight(1f),fontFamily=serif,fontWeight=FontWeight.Bold,fontSize=22.sp)
                        TextButton({nav.open("All Collections")}) {Text("See all ${books.size} books")}
                    }
                }
                items(books.filter {it!==hero}) {book ->
                    Surface(onClick={nav.book(book.first())},shape=rounded,color=paper,contentColor=ink,shadowElevation=2.dp) {
                        Row(Modifier.fillMaxWidth().padding(10.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=space) {
                            AsyncImage(book.first().cover,null,Modifier.size(70.dp).clip(RoundedCornerShape(10.dp)),contentScale=ContentScale.Crop)
                            Column(Modifier.weight(1f)) {
                                Text(book.first().book,fontFamily=serif,fontWeight=FontWeight.Bold,fontSize=18.sp)
                                Text("${book.size} stories",fontFamily=serif,fontStyle=FontStyle.Italic,fontSize=14.sp)
                            }
                            Icon(Icons.Rounded.ChevronRight,null)
                        }
                    }
                }
            }
        }
    }
}
