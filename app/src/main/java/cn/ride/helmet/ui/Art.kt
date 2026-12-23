package cn.ride.helmet.ui

import android.content.Context
import android.graphics.*
import android.view.View
import androidx.core.graphics.PathParser

fun col(hex:String) = Color.parseColor("#$hex")
const val ink="102F2B"
const val pine="106C59"
const val lime="CCFC70"
const val muted="59736D"
const val white="FFFFFF"
const val mist="EDF4F0"
const val red="AE3427"

private val symbols=mapOf(
"总览" to "M3,11L12,3L21,11V21H15V15H9V21H3Z",
"定位" to "M12,22C7,16 4,13 4,10A8,8 0,1 1,20 10Q20,14 12,22ZM15,10A3,3 0,1 1,9 10A3,3 0,1 1,15 10",
"控制" to "M3,7H9M15,7H21M3,17H13M19,17H21M15,7A3,3 0,1 1,9 7A3,3 0,1 1,15 7M19,17A3,3 0,1 1,13 17A3,3 0,1 1,19 17",
"设备" to "M3,14V12A9,9 0,0 1,21 12V14L16,15L13,21L4,19ZM4,13H15M12,7L16,8",
"左转" to "M20,20V13Q20,8 15,8H4M10,2L4,8L10,14",
"右转" to "M4,20V13Q4,8 9,8H20M14,2L20,8L14,14",
"双闪" to "M12,3L22,20H2ZM12,9V13M12,16V16.3",
"关灯" to "M12,2V11M6,5A9,9 0,1 0,18 5",
"雷达" to "M12,12L20,4M17,4A9.5,9.5 0,1 0,20 7M13,7A5,5 0,1 0,17 11",
"防护" to "M12,2L21,6V11Q20,19 12,22Q4,19 3,11V6ZM8,12L11,15L16,9",
"温度" to "M9,14V5A3,3 0,0 1,15 5V14A5,5 0,1 1,9 14M12,10V18",
"湿度" to "M12,2Q5,11 5,15A7,7 0,0 0,19 15Q19,11 12,2ZM9,15L10,17",
"气压" to "M4,19A10,10 0,1 1,20 19ZM12,15L17,9M6,12H7M12,6V7"
)
class Art(c:Context,val name:String,val tint:String):View(c) {
    val p=Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeCap=Paint.Cap.ROUND;strokeJoin=Paint.Join.ROUND }
    override fun onDraw(canvas:Canvas) = with(canvas) {
        fun path(data:String,color:String,w:Float=0f) {
            p.color=col(color)
            p.style=if(w>0) Paint.Style.STROKE else Paint.Style.FILL
            p.strokeWidth=w
            drawPath(PathParser.createPathFromPathData(data)!!,p)
        }
        if(name=="hero") {
            scale(width/180f,height/140f)
            path("M0,130L110,0M35,140L153,0M75,140L180,14M119,140L180,65","28524A",1f)
            path("M15,113Q-5,39 60,17C103,2 152,25 161,66L178,75L141,84L126,125L47,124Z","071E1B")
            path("M16,99C5,39 55,8 103,19Q142,25 159,65L175,73L113,76L72,109L26,109Z",lime)
            path("M22,65Q47,4 119,26Q69,17 54,59Z","EAFFAD")
            path("M16,82L60,67L34,103L18,98ZM71,106L113,74L174,73L126,62Z","90C845")
            path("M24,70L59,60L49,70L24,77ZM74,55L90,29L103,30L88,51ZM100,48L113,33L123,37L115,45Z",ink)
            path("M96,94L119,79L154,78L143,103L119,112Z","418E80")
            path("M120,81L144,80L124,107L109,100Z","85C9B6")
            path("M26,111L79,111L92,103L120,117L132,115L124,128L44,124Z","45675D")
            path("M31,113L67,114","FF9866",4f)
            p.color=col(ink);p.style=Paint.Style.FILL
            drawCircle(83f,93f,13f,p)
            p.color=col("688981");drawCircle(83f,93f,6f,p)
        } else {
            scale(width/24f,height/24f)
            path(symbols.getValue(name),tint,1.8f)
        }
    }
}


