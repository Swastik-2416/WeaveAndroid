package com.c3team21.weave

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*

@Composable fun Rangoli(modifier:Modifier,animated:Boolean=true) {
    val angle=if(animated) rememberInfiniteTransition(label="Mandala").animateFloat(
        0f,360f,infiniteRepeatable(tween(209440,easing=LinearEasing)),label="Spin"
    ) else null
    Canvas(modifier) {
        val u=size.minDimension
        val c=Offset(size.width*.72f,size.height*.5f)
        val gold=Color(0xffdeac4e)
        fun ring(n:Int,r:Float,h:Float,w:Float,fill:Color,phase:Float=0f) {
            val base=c.y-r*u
            val petal=Path().apply {
                moveTo(c.x,base)
                quadraticTo(c.x-w*u,base-h*u*.5f,c.x,base-h*u)
                quadraticTo(c.x+w*u,base-h*u*.5f,c.x,base)
                close()
            }
            repeat(n) { i ->
                rotate(phase+i*360f/n,c) {
                    drawPath(petal,fill)
                    drawPath(petal,gold,style=Stroke(u*.005f))
                    drawCircle(gold,u*.012f,Offset(c.x,base-h*u*.67f))
                }
            }
        }
        rotate(angle?.value ?: 0f,c) {
            for(radius in listOf(.30f,.46f,.62f,.74f)) drawCircle(gold.copy(alpha=.5f),u*radius,c,style=Stroke(u*.004f))
            ring(16,.48f,.20f,.15f,Color(0xff453479))
            ring(12,.34f,.22f,.21f,Color(0xff147d79))
            ring(12,.29f,.19f,.17f,Color(0xffb52f64),15f)
            ring(12,.075f,.155f,.13f,Color(0xffee6319))
            repeat(36) { rotate(it*10f,c) { drawCircle(gold,u*.01f,Offset(c.x,c.y-.70f*u)) } }
            repeat(24) { rotate(it*15f,c) { drawCircle(gold,u*.011f,Offset(c.x,c.y-.255f*u)) } }
            drawCircle(gold,u*.055f,c)
            drawCircle(Color(0xffab294d),u*.028f,c)
        }
    }
}

// Landscape for stories that have no bundled illustration.
@Composable fun Landscape(modifier:Modifier) {
    Canvas(modifier) {
        val w=size.width
        val h=size.height
        drawRect(Brush.verticalGradient(listOf(Color(0xffab4051),Color(0xffffb259),Color(0xffffde89))))
        val sun=Offset(.7f*w,.33f*h)
        repeat(4) { i -> drawCircle(Color(0xffffe795).copy(alpha=.18f),h*(.16f+i*.045f),sun) }
        drawCircle(Color(0xffffedb3),.145f*h,sun)
        listOf(0xffaa5155,0xff80395a,0xff482855,0xff251c41).forEachIndexed { i,tint ->
            val y=(.38f+.13f*i)*h
            val direction=if(i%2==0) 1 else -1
            val hills=Path().apply {
                moveTo(0f,y-.14f*h*direction)
                cubicTo(.38f*w,y-.32f*h*direction,.56f*w,y+.4f*h*direction,w,y-.03f*h*direction)
                lineTo(w,h); lineTo(0f,h); close()
            }
            drawPath(hills,Color(tint))
        }
        for((x,y) in listOf(.21f to .24f,.33f to .18f,.42f to .28f,.53f to .21f,.31f to .31f)) {
            val bird=Path().apply {
                moveTo((x-.035f)*w,(y-.02f)*h)
                quadraticTo(x*w,(y-.02f)*h,x*w,y*h)
                quadraticTo((x+.012f)*w,(y-.04f)*h,(x+.04f)*w,(y-.035f)*h)
            }
            drawPath(bird,Color(0xff391b38),style=Stroke(h*.006f))
        }
    }
}
