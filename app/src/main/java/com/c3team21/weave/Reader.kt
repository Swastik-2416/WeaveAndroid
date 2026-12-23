package com.c3team21.weave

import android.graphics.Typeface
import android.text.*
import android.text.style.ForegroundColorSpan
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import kotlin.math.*

internal fun pageLines(count:Int,height:Int,bottom:(Int)->Int):List<IntRange> = buildList {
    var first=0
    while(first<count) {
        val top=if(first==0) 0 else bottom(first-1)
        var last=first
        while(last+1<count && bottom(last+1)-top<=height) last++
        add(first..last)
        first=last+1
    }
}

internal fun turnDirection(delta:Float,page:Int,last:Int)=when {
    delta>.23f && page<last -> 1
    delta<-.23f && page>0 -> -1
    else -> 0
}

private class Typeset(val body:String,width:Int,height:Int,font:Float,spacing:Float) {
    val cap=body.take(Character.charCount(body.codePointAt(0)))
    private val paint=TextPaint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        typeface=Typeface.SERIF
        textSize=font
        color=ink.toArgb()
    }
    private val text=SpannableString(body).apply {
        setSpan(ForegroundColorSpan(0),0,cap.length,Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    private val indent=min((font*2.6f).roundToInt(),width/3)
    val layout=StaticLayout.Builder.obtain(text,0,text.length,paint,width)
        .setIndents(intArrayOf(indent,indent,0),null)
        .setLineSpacing(spacing,1f).setIncludePad(false)
        .setJustificationMode(android.graphics.text.LineBreaker.JUSTIFICATION_MODE_INTER_WORD).build()
    val pages=pageLines(layout.lineCount,height,layout::getLineBottom)
}

// A moving crease reveals the next sheet. The reflected edge travels twice as far as the fold.
private fun Modifier.curl(turn:Float,tilt:Float)=drawWithContent {
    if(turn<=0f) {drawContent();return@drawWithContent}
    if(turn>=1f) return@drawWithContent
    val w=size.width
    val h=size.height
    val x=w*(1-turn)
    val bend=sin(PI*turn).toFloat()*min(w,h)*.11f
    val slant=bend*tilt
    val top=x+slant
    val end=x-slant
    val face=Path().apply {
        moveTo(0f,0f);lineTo(top,0f);quadraticTo(x+bend*.6f,h/2,end,h);lineTo(0f,h);close()
    }
    clipPath(face) { this@drawWithContent.drawContent() }
    val shadow=Path().apply {
        moveTo(top,0f);quadraticTo(x+bend*.6f,h/2,end,h)
        lineTo(end+bend,h);quadraticTo(x+bend*1.6f,h/2,top+bend,0f);close()
    }
    val axis=Offset(x-bend,h/2)
    drawPath(shadow,Brush.linearGradient(listOf(ink.copy(.48f),Color.Transparent),Offset(x,h/2),Offset(x+bend,h/2+2*slant*bend/h)))
    val flap=Path().apply {
        moveTo(top,0f);quadraticTo(x+bend*.6f,h/2,end,h)
        lineTo(2*end-w,h);quadraticTo(2*x-w-bend,h/2,2*top-w,0f);close()
    }
    drawPath(flap,Brush.linearGradient(listOf(Color(0xffdbc399),paper,Color(0xfffffbeb),Color(0xffb59669)),
        axis,Offset(x+bend*.34f,h/2+2*slant*bend/h)))
}

@Composable fun Reader(story:Story,m:WeaveModel) {
    val paperBrush=Brush.horizontalGradient(listOf(Color(0xffe7d5ae),paper,Color(0xfffff8e9),paper,Color(0xffefe0c2)))
    BoxWithConstraints(Modifier.fillMaxSize().background(paperBrush).safeDrawingPadding()) {
        val density=LocalDensity.current
        val font=with(density) {m.fontSize.sp.toPx()}
        val w=constraints.maxWidth
        val h=constraints.maxHeight
        val margin=with(density) {26.dp.roundToPx()}
        val inset=with(density) {56.dp.roundToPx()}
        val layout=remember(story.id,w,h,font) {
            Typeset(story.body.ifBlank {" "},max(1,w-2*margin),max(1,h-2*inset),font,with(density){6.dp.toPx()})
        }
        val last=layout.pages.size
        var page by remember(layout) {mutableIntStateOf((m.progress(story)*last).roundToInt().coerceIn(0,last))}
        var controls by remember { mutableStateOf(false) }
        var drag by remember(layout) { mutableFloatStateOf(0f) }
        var tilt by remember {mutableFloatStateOf(1f)}
        var settling by remember(layout) {mutableStateOf(false)}
        val scope=rememberCoroutineScope()
        fun finish(direction:Int) {
            if(settling || page+direction !in 0..last) return
            settling=true
            scope.launch {
                animate(drag,direction.toFloat(),animationSpec=tween(320,easing=FastOutSlowInEasing)) {value,_ -> drag=value}
                if(direction!=0) {
                    page+=direction
                    m.recordPage(story,page.toFloat()/last)
                }
                drag=0f
                settling=false
            }
        }
        Box(Modifier.fillMaxSize().clipToBounds()
            .semantics {
                stateDescription=if(page==0) "Cover" else "Page $page of $last"
                customActions=listOf(CustomAccessibilityAction("Previous page") {finish(-1);page>0},
                    CustomAccessibilityAction("Next page") {finish(1);page<last})
            }
            .pointerInput(layout) {
                detectHorizontalDragGestures(
                    onDragStart={tilt=if(it.y<h/2) -1f else 1f},
                    onDragCancel={finish(0)},onDragEnd={finish(turnDirection(drag,page,last))}
                ) {change,dx ->
                    if(!settling) {
                        change.consume()
                        drag=(drag-dx/w).coerceIn(if(page>0) -1f else 0f,if(page<last) 1f else 0f)
                    }
                }
            }.pointerInput(layout) {
                detectTapGestures { when {
                    it.x<w*.2f && page>0 -> finish(-1)
                    it.x>w*.8f && page<last -> finish(1)
                    else -> controls=!controls
                } }
            }) {
            val under=if(drag>0) page+1 else page
            val over=if(drag<0) page-1 else page
            for(index in under downTo over) key(index) {
                val fraction=if(index!=over) 0f else if(drag<0) 1+drag else drag
                Box(Modifier.fillMaxSize().curl(fraction,tilt).background(paperBrush)) {
                    if(index==0) {
                        Column(Modifier.fillMaxSize().padding(horizontal=26.dp,vertical=52.dp).verticalScroll(rememberScrollState()),
                            verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                            Box {
                                AsyncImage(story.image,null,Modifier.fillMaxWidth().height(240.dp).clip(rounded).border(2.dp,gold,rounded),
                                    contentScale=ContentScale.Crop)
                                Seal(story.chapter,Modifier.align(Alignment.BottomCenter).offset(y=16.dp))
                            }
                            Text(story.title,Modifier.padding(top=28.dp),color=ink,fontFamily=serif,fontSize=25.sp,lineHeight=30.sp,
                                textAlign=TextAlign.Center,fontWeight=FontWeight.Bold)
                            Text(story.subtitle,Modifier.padding(vertical=12.dp),color=ink,fontFamily=serif,fontStyle=FontStyle.Italic,
                                fontSize=16.sp,textAlign=TextAlign.Center)
                            TextButton({finish(1)}) {Text(ui("Turn the page to begin  ›"),fontFamily=serif,color=Color(0xff795321))}
                        }
                    } else {
                        val lines=layout.pages[index-1]
                        val typeset=layout.layout
                        val content=layout.body.substring(typeset.getLineStart(lines.first),typeset.getLineEnd(lines.last))
                        Canvas(Modifier.fillMaxSize().padding(horizontal=26.dp,vertical=56.dp).semantics {contentDescription=content}) {
                            val top=typeset.getLineTop(lines.first).toFloat()
                            clipRect(bottom=typeset.getLineBottom(lines.last)-top) {
                                translate(top=-top) { drawIntoCanvas {typeset.draw(it.nativeCanvas)} }
                            }
                        }
                        if(index==1) Text(layout.cap,Modifier.padding(start=26.dp,top=56.dp).clearAndSetSemantics {},
                            fontSize=(m.fontSize*2.25).sp,lineHeight=(m.fontSize*2.5).sp,fontFamily=serif,fontWeight=FontWeight.Bold,color=Color(0xff976819))
                        Text(if(controls) "$index of $last" else "—  $index  —",Modifier.align(Alignment.BottomCenter).padding(bottom=14.dp),
                            color=ink,fontFamily=serif,fontSize=13.sp)
                    }
                }
            }
        }
        if(controls) Row(Modifier.fillMaxWidth().background(paper),verticalAlignment=Alignment.CenterVertically) {
            IconButton({m.navigator.back()}) {Icon(Icons.Rounded.Close,"Close",tint=ink)}
            Spacer(Modifier.weight(1f))
            TextButton({m.resize(-2)}) {Text("A−",color=ink)}
            TextButton({m.resize(2)}) {Text("A+",color=ink)}
            IconButton({m.save(story)}) {Icon(if(story.title in m.saved) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,"Bookmark",tint=ink)}
        } else Text("Chapter ${story.chapter} • ${story.title}",Modifier.align(Alignment.TopCenter).padding(16.dp),
            fontSize=14.sp,fontFamily=serif,color=ink,maxLines=1,overflow=TextOverflow.Ellipsis)
    }
}
