package cn.ride.helmet

import android.app.Instrumentation
import android.content.Intent
import android.os.*
import android.widget.ScrollView

class ScrollSmoke:Instrumentation() {
    override fun onCreate(args:Bundle?) { super.onCreate(args); start() }
    override fun onStart() {
        val result=runCatching {
            val a=startActivitySync(Intent(targetContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            val cls=a.javaClass
            val receive=cls.getDeclaredMethod("receive",String::class.java,Long::class.javaPrimitiveType).apply { isAccessible=true }
            fun update(i:Int) {
                receive.invoke(a,"S,0,1,25.$i,61,1,121.234567,31.234567,12.3,${1+i%2},OFF,1,0,MONITOR,0,0",SystemClock.elapsedRealtime())
                receive.invoke(a,"X,1,10084$i,1,manual,2,1,${i%2}",SystemClock.elapsedRealtime())
            }
            runOnMainSync {
                cls.getDeclaredMethod("go",Int::class.javaPrimitiveType).apply { isAccessible=true }.invoke(a,2)
                update(0)
            }
            Thread.sleep(350)
            val view=cls.getDeclaredField("scroll").apply { isAccessible=true }.get(a) as ScrollView
            var before=0
            runOnMainSync { view.scrollTo(0,10000); before=view.scrollY }
            check(before>0) { "page does not scroll" }
            for(i in 1..5) {
                runOnMainSync { update(i) }
                Thread.sleep(180)
                var after=0
                runOnMainSync { after=view.scrollY }
                check(after==before) { "update $i: $before -> $after" }
            }
            "PASS: 5 S/X refreshes at scrollY=$before"
        }
        finish(if(result.isSuccess) -1 else 0,Bundle().apply { putString("scroll",result.getOrElse{it.toString()}) })
    }
}
