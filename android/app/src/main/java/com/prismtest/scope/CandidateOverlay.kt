package com.prismtest.scope

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import kotlin.math.max

/** One renderer for live preview and marked PNGs; all coordinates belong to that frame.
 * Shape encodes the requested candidate type. Final colors retain the top-ten rank rule. */
object CandidateOverlay {
    const val MAX_FINAL = 10
    fun rankColor(index: Int): Int = when(index) {
        in 0..2 -> Color.rgb(255,59,48)
        in 3..5 -> Color.rgb(255,149,0)
        else -> Color.rgb(255,214,10)
    }
    fun liveColor(type: DefectType): Int = when(type) {
        DefectType.DIG -> Color.rgb(255,200,87)
        DefectType.SCRATCH -> Color.rgb(69,214,255)
        DefectType.HAZE -> Color.rgb(221,160,255)
        DefectType.STAIN -> Color.rgb(255,176,104)
        DefectType.WHITE -> Color.rgb(92,227,193)
        DefectType.BLACK -> Color.rgb(255,135,168)
    }
    fun draw(canvas: Canvas, frame: RectF, stats: RoiStats, types: Set<DefectType>, ranked: Boolean,
             font: Float, stroke: Float) {
        val paint=Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth=stroke; textSize=font; typeface=Typeface.DEFAULT_BOLD }
        val labels=mutableListOf<RectF>()
        val limit=if(ranked) MAX_FINAL else max(1,8/types.size.coerceAtLeast(1))
        fun x(v: Float)=frame.left+v*frame.width()
        fun y(v: Float)=frame.top+v*frame.height()
        for(type in DefectType.entries.filter { it in types && DefectLocations.localized(it,stats) }) {
            DefectLocations.candidates(type,stats).take(limit).forEachIndexed { index,c ->
                val b=c.bounds
                val bounds=RectF(x(b.left),y(b.top),x(b.right),y(b.bottom))
                val cx=bounds.centerX();val cy=bounds.centerY()
                val color=if(ranked) rankColor(index) else liveColor(type)
                val radius=max(frame.width()/100f,max(bounds.width(),bounds.height())/2+frame.width()/250f)
                paint.color=color; paint.style=Paint.Style.STROKE; paint.strokeWidth=stroke; paint.pathEffect=null
                when(type) {
                    DefectType.DIG -> canvas.drawCircle(cx,cy,radius,paint)
                    DefectType.WHITE -> {
                        val diamond=Path().apply { moveTo(cx,cy-radius);lineTo(cx+radius,cy);lineTo(cx,cy+radius);lineTo(cx-radius,cy);close() }
                        canvas.drawPath(diamond,paint)
                    }
                    DefectType.BLACK -> {
                        canvas.drawLine(cx-radius,cy-radius,cx+radius,cy+radius,paint)
                        canvas.drawLine(cx-radius,cy+radius,cx+radius,cy-radius,paint)
                    }
                    DefectType.SCRATCH -> if(c.points.size>=2) {
                        val path=Path().apply { moveTo(x(c.points[0].x),y(c.points[0].y));
                            c.points.drop(1).forEach { lineTo(x(it.x),y(it.y)) } }
                        paint.color=Color.argb(65,Color.red(color),Color.green(color),Color.blue(color))
                        paint.strokeWidth=stroke*4;canvas.drawPath(path,paint)
                        paint.color=color;paint.strokeWidth=stroke;canvas.drawPath(path,paint)
                    }
                    DefectType.STAIN -> canvas.drawRoundRect(bounds,stroke*3,stroke*3,paint)
                    DefectType.HAZE -> {
                        val area=Path().apply {
                            if(c.points.size>=3) { moveTo(x(c.points[0].x),y(c.points[0].y));
                                c.points.drop(1).forEach { lineTo(x(it.x),y(it.y)) };close() }
                            else addRect(bounds,Path.Direction.CW)
                        }
                        paint.style=Paint.Style.FILL
                        paint.color=Color.argb(45,Color.red(color),Color.green(color),Color.blue(color));canvas.drawPath(area,paint)
                        paint.style=Paint.Style.STROKE;paint.color=color
                        paint.pathEffect=DashPathEffect(floatArrayOf(stroke*4,stroke*3),0f);canvas.drawPath(area,paint)
                        paint.pathEffect=null
                    }
                }
                // Dig's existing numbered circles are retained. Other shapes name the
                // requested type so red/orange/yellow rank colors do not obscure its meaning.
                val text=if(type==DefectType.DIG && ranked) "${index+1}" else "${type.label} ${index+1}"
                paint.style=Paint.Style.FILL;paint.color=color
                val textWidth=paint.measureText(text)
                var lx=(bounds.right+stroke*3).coerceIn(frame.left,max(frame.left,frame.right-textWidth-stroke*2))
                var ly=bounds.top.coerceIn(frame.top+font,max(frame.top+font,frame.bottom-font*.3f))
                var label=RectF(lx-stroke,ly-font,lx+textWidth+stroke,ly+font*.25f)
                repeat(6) {
                    if(labels.any { RectF.intersects(it,label) } && ly+font*1.3f<frame.bottom) {
                        ly+=font*1.3f;label=RectF(lx-stroke,ly-font,lx+textWidth+stroke,ly+font*.25f)
                    }
                }
                if(type!=DefectType.DIG || !ranked) {
                    paint.color=Color.argb(175,0,0,0);canvas.drawRoundRect(label,stroke,stroke,paint);paint.color=color
                }
                canvas.drawText(text,lx,ly,paint);labels+=label
            }
        }
    }
}
