package cn.ride.helmet.ui

import android.content.Context
import android.graphics.*
import android.net.http.HttpResponseCache
import android.os.SystemClock
import android.util.LruCache
import android.view.MotionEvent
import android.view.View
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import kotlin.math.*

/** WGS-84 input, Web Mercator display. Tiles never set the current fix. */
class HelmetMap(context:Context):View(context) {
    private val d=resources.displayMetrics.density
    private val tile=256f*d
    private val paint=Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val pool=Executors.newFixedThreadPool(2)
    private val cache=LruCache<String,Bitmap>(32)
    private val loading=mutableSetOf<String>()
    private val failed=mutableMapOf<String,Long>()
    private var zoom=15
    private var follow=true
    private var point:PointF?=null
    private var cx=0.0
    private var cy=0.0
    private var px=0f
    private var py=0f
    @Volatile private var generation=0
    private val scale get()=(1 shl zoom)*tile.toDouble()
    init {
        runCatching {
            if(HttpResponseCache.getInstalled()==null)
                HttpResponseCache.install(File(context.cacheDir,"osm"),32L*1024*1024)
        }
        contentDescription="头盔实时位置，可拖动地图"
    }
    fun fix(lon:Double,lat:Double) {
        val first=point==null
        point=PointF(lon.toFloat(),lat.toFloat())
        if(first || follow) center() else invalidate()
    }
    private fun mx(lon:Float)=(lon.toDouble()+180)/360
    private fun my(lat:Float)=(1-asinh(tan(Math.toRadians(lat.toDouble().coerceIn(-85.0511,85.0511))))/PI)/2
    fun center() {
        point?.let { cx=mx(it.x);cy=my(it.y) }
        follow=true
        invalidate()
    }
    fun retry() { failed.clear();center() }
    fun zoom(step:Int) { zoom=(zoom+step).coerceIn(3,18);invalidate() }
    fun reset() {
        point=null
        generation++
        failed.clear()
        invalidate()
    }
    fun dispose() { reset();pool.shutdownNow() }

    private fun request(key:String) {
        if(pool.isShutdown || key in failed || !loading.add(key)) return
        val token=generation
        pool.execute {
            if(token!=generation) { post { loading.remove(key);invalidate() };return@execute }
            val result=runCatching {
                val http=URL("https://tile.openstreetmap.de/$key.png").openConnection() as HttpURLConnection
                try {
                    http.connectTimeout=5500
                    http.readTimeout=6500
                    http.setRequestProperty("User-Agent","SmartHelmetAndroid/0.2 (cn.ride.helmet; Android student project)")
                    http.inputStream.use { BitmapFactory.decodeStream(it) }
                } finally { http.disconnect() }
            }.getOrNull()
            post {
                loading.remove(key)
                if(token==generation) {
                    if(result!=null) cache.put(key,result) else failed[key]=SystemClock.elapsedRealtime()
                }
                invalidate()
            }
        }
    }
    override fun onDraw(c:Canvas) {
        c.drawColor(col("E1ECE6"))
        val pos=point ?: return
        val left=cx*scale-width/2
        val top=cy*scale-height/2
        var missing=false
        var visible=false
        val count=1 shl zoom
        for(x in floor(left/tile).toInt()..floor((left+width)/tile).toInt())
            for(y in floor(top/tile).toInt()..floor((top+height)/tile).toInt()) {
                if(y !in 0 until count) continue
                val key="$zoom/${Math.floorMod(x,count)}/$y"
                val data=cache.get(key)
                if(data==null) {
                    if(key in failed) missing=true else request(key)
                } else {
                    visible=true
                    val a=(x*tile.toDouble()-left).roundToInt()
                    val b=(y*tile.toDouble()-top).roundToInt()
                    c.drawBitmap(data,null,Rect(a,b,a+ceil(tile).toInt(),b+ceil(tile).toInt()),paint)
                }
            }
        if(visible) {
            val x=((mx(pos.x)-cx)*scale+width/2).toFloat()
            val y=((my(pos.y)-cy)*scale+height/2).toFloat()
            paint.color=col("50106C59");c.drawCircle(x,y,21*d,paint)
            paint.color=Color.WHITE;c.drawCircle(x,y,12*d,paint)
            paint.color=col(pine);c.drawCircle(x,y,9*d,paint)
            paint.color=col(lime);c.drawCircle(x,y,4*d,paint)
        }
        if(missing || !visible) {
            paint.color=Color.WHITE;c.drawRect(0f,0f,width.toFloat(),32*d,paint)
            paint.color=col(ink);paint.textSize=13*d
            c.drawText(if(missing)"底图加载失败 · 点回到头盔重试" else "正在加载底图…",10*d,21*d,paint)
        }
    }
    override fun onTouchEvent(e:MotionEvent):Boolean {
        when(e.actionMasked) {
            MotionEvent.ACTION_DOWN -> parent.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_MOVE -> {
                follow=false
                cx=(cx+(px-e.x)/scale).coerceIn(0.0,1.0)
                cy=(cy+(py-e.y)/scale).coerceIn(0.0,1.0)
                invalidate()
            }
            else -> parent.requestDisallowInterceptTouchEvent(false)
        }
        px=e.x;py=e.y
        return true
    }
}
