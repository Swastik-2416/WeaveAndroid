package com.c3team21.weave

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt

internal fun tabPosition(fraction:Float,count:Int,rtl:Boolean):Float =
    ((if(rtl) 1f-fraction else fraction)*count-.5f).coerceIn(0f,count-1f)

@Composable fun SlidingTabs(title:String,onSelect:(String)->Unit) {
    val selected=tabs.indexOf(title).coerceAtLeast(0)
    val rtl=LocalLayoutDirection.current==LayoutDirection.Rtl
    val feedback=LocalHapticFeedback.current
    val select by rememberUpdatedState(onSelect)
    var drag by remember { mutableStateOf<Float?>(null) }
    val active=drag?.roundToInt() ?: selected
    val position by animateFloatAsState(drag ?: selected.toFloat(),
        animationSpec=if(drag!=null) snap() else spring(dampingRatio=.84f,stiffness=480f),label="Selected tab")
    Surface(Modifier.navigationBarsPadding().padding(horizontal=10.dp,vertical=8.dp),
        shape=CircleShape,shadowElevation=8.dp,color=colors.surface) {
        BoxWithConstraints(Modifier.fillMaxWidth().padding(5.dp).height(64.dp)
            .pointerInput(rtl,selected) {
                fun track(x:Float) {
                    val value=tabPosition(x/size.width,tabs.size,rtl)
                    if(value.roundToInt()!=(drag?.roundToInt() ?: selected))
                        feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    drag=value
                }
                detectHorizontalDragGestures(
                    onDragStart={track(it.x)},
                    onDragCancel={drag=null},
                    onDragEnd={
                        val destination=drag?.roundToInt()
                        drag=null
                        if(destination!=null && destination!=selected) select(tabs[destination])
                    }
                ) { change,_ -> change.consume(); track(change.position.x) }
            }) {
            val slot=maxWidth/tabs.size
            Box(Modifier.width(slot).fillMaxHeight().offset { IntOffset((position*slot.toPx()).roundToInt(),0) }
                .graphicsLayer { scaleX=if(drag!=null) 1.09f else 1f }
                .background(colors.primary.copy(alpha=if(drag==null) .13f else .21f),CircleShape))
            Row(Modifier.fillMaxSize().selectableGroup()) {
                tabs.forEachIndexed { index,name ->
                    val ink=if(active==index) colors.primary else colors.onSurfaceVariant
                    Column(Modifier.weight(1f).fillMaxHeight().clip(CircleShape)
                        .selectable(selected==index,role=Role.Tab,onClick={if(index!=selected) select(name)}),
                        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
                        Icon(icons[index],null,Modifier.size(if(index==active && drag!=null) 28.dp else 24.dp),tint=ink)
                        Text(ui(name),color=ink,fontWeight=FontWeight.SemiBold,maxLines=1,
                            fontSize=if(index==2 && slot<76.dp) 10.sp else 11.sp,letterSpacing=0.sp)
                    }
                }
            }
        }
    }
}
