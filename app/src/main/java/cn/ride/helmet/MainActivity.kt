package cn.ride.helmet

import cn.ride.helmet.domain.*
import cn.ride.helmet.data.Radio
import cn.ride.helmet.ui.*
import android.app.*
import android.content.*
import android.graphics.*
import android.graphics.drawable.GradientDrawable
import android.os.*
import android.view.*
import android.widget.*
import android.widget.LinearLayout.LayoutParams
import android.net.Uri

class MainActivity:Activity() {
    private val handler=Handler(Looper.getMainLooper())
    private val now get()=SystemClock.elapsedRealtime()
    private lateinit var root:LinearLayout
    private lateinit var scroll:ScrollView
    private lateinit var header:LinearLayout
    private lateinit var body:LinearLayout
    private lateinit var nav:LinearLayout
    private var renderedTab=-1
    private var controlsKey:List<Any?>?=null
    private lateinit var radio:Radio
    private val map by lazy { HelmetMap(this) }
    private var lampExtensions=false
    private var acceptedBrightness=""
    private var lastStamp="—"
    private var recentCard="—"
    private var command=""
    private var waitReadback=""
    private var readDeadline=0L
    private val seen=linkedSetOf<String>()
    private fun stamp()=java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.CHINA).format(java.util.Date())
    private fun notice(t:String) { Toast.makeText(this,t,Toast.LENGTH_SHORT).show() }
    private fun checkReadback() {
        val parts=waitReadback.split(',')
        if(parts.size!=3 || !extended) return
        val b=extensionData
        val v=parts[2]
        val ok=when(parts[1]) {
            "fan"->when(v) {
                "on","off"->b[3]==if(v=="on") "1" else "0"
                "manual","auto"->b[4]==v
                else->b[5]==(listOf("low","mid","high").indexOf(v)+1).toString()
            }
            "buzzer","vibration"->b[if(parts[1]=="buzzer") 6 else 7]==if(v=="on") "1" else "0"
            else->false
        }
        if(ok) { waitReadback=""; info="头盔已确认设置" }
    }
    private var tab=0
    private var connection="未连接"
    private var info=""
    private var pending:Long?=null
    private var s=listOf<String>()
    private var extensionData=listOf<String>()
    private var last=0L
    private var extra=0L
    private var eventPoint=""

    private val fresh get()=s.isNotEmpty() && last>0 && now-last<=3000
    private val extended get()=fresh && extensionData.isNotEmpty() && now-extra<=3000
    private val unlocked get()=fresh && s[1]=="0"
    private val control get()=unlocked && pending==null && radio.ready && !radio.writing
    private val gps get()=fresh && s[5]=="1" && s[6].num(-180.0,180.0)!=null && s[7].num(-90.0,90.0)!=null
    private val light get()=if(fresh) lights[s[10]] ?: "未知" else null
    private val tabs=listOf("总览","定位","控制","设备")
    private fun reset() {
        lampExtensions=false;acceptedBrightness=""
        info=if(pending!=null || waitReadback.isNotEmpty()) "连接中断，执行结果未知" else ""
        pending=null
        s=emptyList();extensionData=emptyList();last=0;extra=0;eventPoint="";seen.clear();waitReadback="";recentCard="—";lastStamp="—";map.reset()
    }
    private fun stale() {
        if(pending!=null || radio.writing) { radio.close("命令中断，请重连");return }
        map.reset()
        last=-10000;extensionData=emptyList();waitReadback=""
        info="主控离线，控制已停用"
    }
    private fun receive(line:String, receivedAt:Long) {
        val a=line.split(',')
        val prev=s to extensionData
        if(a.validX()) {
            if(!fresh || now-receivedAt>3000) return
            val changed=!extended || extensionData!=a
            extensionData=a;extra=receivedAt
            val waiting=waitReadback.isNotEmpty()
            checkReadback()
            if(changed || waiting) render()
            return
        }
        when(a[0]) {
            "S" -> {
                if(!a.validS() || now-receivedAt>3000) return
                val refresh=!fresh
                lastStamp=stamp()
                if(refresh) { extensionData=emptyList();info="" }
                if(s.getOrNull(14)!=a[14] || a[13] !in listOf("SOS","COUNTDOWN")) eventPoint=""
                s=a
                last=receivedAt
                if(!gps) map.reset()
                if(!refresh && prev.first==s && tab!=1 && tab!=3) return
            }
            "E" -> {
                if(!fresh && a.getOrNull(1)!="fall") return
                if(a.getOrNull(1)=="card" && a.size!=3) return
                val b=s.ifEmpty { "S,1,0,,,0,,,,0,OFF,0,0,MONITOR,0,0".split(',') }.toMutableList()
                when(a.getOrNull(1)) {
                    "card" -> when(a.getOrNull(2)) {
                        "locked"->{b[1]="1";recentCard="回锁 · "+stamp();notice("已刷卡回锁")}
                        "unlocked"->{b[1]="0";recentCard="解锁 · "+stamp();notice("已刷卡解锁")}
                        else->return
                    }
                    "radar" -> if(a.size==4 && a[2] in listOf("online","offline") && a[3] in listOf("0","1","2")){
                        b[11]=if(a[2]=="online") "1" else "0"; b[12]=a[3]
                    }
                    "fall" -> {
                        if(a.size!=7 || a[2].uint()==null || a[4] !in listOf("0","1")) return
                        val key=a[2]+":"+a[3]
                        if(key in seen) return
                        if(a[3]=="countdown" && b[14]==a[2] && b[13]=="SOS") return
                        b[13]=when(a[3]) {
                            "countdown"->"COUNTDOWN"
                            "sos"->"SOS"
                            "cancel","cleared"->"WAIT_RECOVER"
                            "recovered"->"MONITOR"
                            else->return
                        }
                        seen.add(key)
                        if(seen.size>128) seen.remove(seen.first())
                        when(a[3]) {
                            "cancel" -> notice("倒计时已取消，等待恢复")
                            "recovered" -> notice("监测已恢复")
                            "cleared" -> notice("头盔已解除 SOS")
                        }
                        b[14]=a[2];b[15]="–"
                        eventPoint=if(a[4]=="1" && a[5].num(-180.0,180.0)!=null && a[6].num(-90.0,90.0)!=null) a[5]+", "+a[6] else ""
                    }
                }
                s=b
            }
            "write_complete" -> Unit
            "L","A" -> {
                if(line=="L,reset") {
                    if(pending!=null || radio.writing) { radio.close("主控重启，请重新连接"); return }
                    reset();info="主控重启，等待状态"
                }
                else if(line=="L,offline") stale()
                else if(pending!=null) {
                    info=when(line) {
                        "A,OK"->if(command.startsWith("C,brightness,")) {
                            acceptedBrightness=brightnessNames[command.substringAfterLast(',')].orEmpty()
                            "亮度$acceptedBrightness 请求已受理，设备未回报实际档位"
                        } else if(command.startsWith("C,light,")) "已受理，灯效以头盔上报为准" else {
                            waitReadback=command;readDeadline=now+3000
                            "已受理，等待设置回读"
                        }
                        "A,LOCKED"->{s=s.toMutableList().apply { if(isNotEmpty()) set(1,"1") };"请刷卡解锁"}
                        "A,ERR"->"主控拒绝命令"
                        "L,busy"->"设备忙，请稍后操作"
                        "L,timeout"->{ waitReadback="";last=-10000;extensionData=emptyList();map.reset();"主控超时，执行结果未知" }
                        else->return
                    }
                    pending=null
                }
            }
            else->return
        }
        render()
    }
    private fun send(group:String,value:String) {
        if(!control) return
        val cmd=if(group=="light" || group=="brightness") {
            lampCommand(group,value,unlocked,lampExtensions) ?: return
        } else {
            if(!extended || waitReadback.isNotEmpty()) return
            "C,$group,$value"
        }
        val at=now
        command=cmd;pending=at;info="等待头盔确认…"
        if(radio.send(cmd)) {
            handler.postDelayed({
                if(pending==at) { radio.close("命令超时，请重连") }
            },2500)
        } else { radio.close("写入失败，请重新连接"); return }
        render()
    }
    private val tick=object:Runnable {
        override fun run() {
                if(waitReadback!="" && now>=readDeadline) { waitReadback="";info="未确认设置，以头盔当前值为准";render() }
                if(last>0 && !fresh) { stale();render() }
                else if(extensionData.isNotEmpty() && !extended) { extensionData=emptyList();if(waitReadback!="") info="设置未确认，扩展状态已过期";waitReadback="";render() }
            radio.checkBluetooth()
            handler.postDelayed(this,500)
        }
    }
    override fun onCreate(state:Bundle?) {
        super.onCreate(state)
        radio=Radio(this,{ connection=it;if(!radio.ready) reset();render() },::receive)
        root=LinearLayout(this).apply {
            orientation=1
            setBackgroundColor(col("F3F7F4"))
            setOnApplyWindowInsetsListener { v,i->
                val bar=i.getInsets(WindowInsets.Type.systemBars())
                v.setPadding(bar.left,bar.top,bar.right,bar.bottom);i
            }
        }
        setContentView(root)
        window.insetsController?.setSystemBarsAppearance(24,24)
        header=root.panel()
        scroll=ScrollView(this)
        body=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL
            setPadding(dp(18),0,dp(18),dp(18))
        }
        scroll.addView(body)
        root.addView(scroll,LayoutParams(-1,0,1f))
        nav=root.panel(68,white,true,round=0)
        render()
        tick.run()
    }
    override fun onDestroy() { handler.removeCallbacksAndMessages(null);radio.close("");map.dispose();super.onDestroy() }
    private fun search() {
        info="";reset()
        val permissions=arrayOf("android.permission.BLUETOOTH_SCAN","android.permission.BLUETOOTH_CONNECT")
        if(permissions.any { checkSelfPermission(it)!=0 }) {
            radio.close("等待附近设备权限")
            requestPermissions(permissions,1)
        } else radio.search()
    }
    override fun onRequestPermissionsResult(code:Int,names:Array<out String>,results:IntArray) {
        super.onRequestPermissionsResult(code,names,results)
        if(results.isNotEmpty() && results.all { it==0 }) radio.search() else radio.close("未授予附近设备权限")
    }
    private fun dp(n:Int)=(resources.displayMetrics.density*n+0.5f).toInt()
    private fun box(bg:String="",r:Int=18)=GradientDrawable().apply {
        setColor(col(bg));cornerRadius=dp(r).toFloat()
    }
    private fun LinearLayout.panel(h:Int=0,bg:String="",row:Boolean=false,w:Float=0f,pad:Int=0,round:Int=20):LinearLayout {
        val child=LinearLayout(this@MainActivity)
        child.orientation=if(row) 0 else 1
        child.gravity=Gravity.CENTER_VERTICAL
        if(bg!="") child.background=box(bg,round)
        child.setPadding(dp(pad),dp(pad),dp(pad),dp(pad))
        addView(child,LayoutParams(if(w>0)0 else -1,if(h>0)dp(h) else -2,w))
        return child
    }
    private fun LinearLayout.gap(n:Int) {
        addView(Space(this@MainActivity),LayoutParams(dp(n),dp(n)))
    }
    private fun LinearLayout.txt(t:String,sz:Int=14,color:String=ink,bold:Boolean=false,weight:Float=0f,center:Boolean=false):TextView {
        val v=TextView(this@MainActivity)
        v.text=t;v.textSize=sz.toFloat();v.setTextColor(col(color))
        if(bold) v.typeface=Typeface.DEFAULT_BOLD
        v.includeFontPadding=false
        if(center) v.gravity=Gravity.CENTER
        addView(v,LayoutParams(if(weight>0)0 else if(center)-1 else -2,-2,weight))
        return v
    }
    private fun LinearLayout.icon(key:String,n:Int,c:String) { addView(Art(this@MainActivity,key,c),dp(n),dp(n)) }
    private fun go(i:Int) { tab=i;scroll.scrollTo(0,0);render() }
    private fun LinearLayout.title(t:String,caption:String="") {
        panel(46,row=true).apply { txt(t,17,ink,true,1f);txt(caption,12,muted) }
    }
    private fun LinearLayout.button(t:String,enabled:Boolean=true,active:Boolean=false,click:()->Unit) {
        panel(46,if(!enabled)"E5EBE7" else if(active)pine else white,w=1f,round=14).apply {
            txt(t,14,if(!enabled)"82918C" else if(active)white else ink,true,center=true)
            if(enabled) setOnClickListener { click() }
        }
    }
    private fun LinearLayout.lamps() {
        panel(row=true).apply {
            listOf("左转","双闪","右转","关灯").forEachIndexed { i,t->
                if(i>0) gap(8)
                val on=control && light==t
                panel(76,if(on)lime else white,w=1f,round=16).apply {
                    gravity=Gravity.CENTER
                    val color=if(!control)"9EABA6" else if(i==1) "C75630" else ink
                    icon(t,24,color);gap(5);txt(t,13,color,true)
                    if(control) setOnClickListener { send("light",listOf("left","hazard","right","off")[i]) }
                }
            }
        }
    }
    private fun LinearLayout.home() {
        panel(174,ink,true,pad=17,round=24).apply {
            panel(w=1f).apply {
                txt(if(!fresh)"等待连接" else if(unlocked)"●   已解锁" else "●   已锁定",14,lime,true)
                gap(10)
                txt(if(gps && s[8].num(0.0,1000.0)!=null)s[8] else "– –",46,white,true)
                txt("骑行速度   km/h",12,"B9D3CC")
            }
            addView(Art(this@MainActivity,"hero",lime),dp(161),dp(126))
            setOnClickListener { go(3) }
        }
        gap(12)
        panel(66,white,true,pad=13).apply {
            listOf("雷达","防护").forEachIndexed { i,k->
                panel(row=true,w=1f).apply {
                    icon(k,24,pine);gap(9)
                    panel(w=1f).apply {
                        txt(if(i==0)"后方雷达" else "跌倒检测",12,muted)
                        val v=when {
                            !fresh->"未知"
                            i==0->if(s[11]=="0")"未联机" else listOf("无预警","一级预警","二级预警")[s[12].toInt()]
                            s[13]=="MONITOR" && !unlocked->"未布防"
                            else->stages[s[13]]?:"未知"
                        }
                        txt(v,15,ink,true)
                    }
                }
            }
        }
        title("头盔环境",if(fresh) "风扇  "+listOf("已关闭","低档","中档","高档")[s[9].toInt()] else "")
        panel(94,white,true,pad=11).apply {
            val values=listOf(if(fresh)s[3].num(-100.0,150.0)?.toString() else null,
                if(fresh)s[4].num(0.0,100.0)?.let { it.toString().removeSuffix(".0") } else null,
                if(extended)extensionData[2].toLongOrNull()?.let { "%.1f".format(it/100.0) } else null)
            listOf("温度","湿度","气压").forEachIndexed { i,k->
                panel(w=1f).apply {
                    gravity=Gravity.CENTER
                    panel(row=true).apply { gravity=Gravity.CENTER;icon(k,16,pine);gap(3);txt(k,12,muted) }
                    gap(6)
                    txt((values[i]?:"–")+" "+listOf("℃","%","hPa")[i],if(i==2)15 else 18,ink,true)
                }
            }
        }
        title("快捷灯光",if(control)"当前 · "+light else "暂不可用")
        lamps()
        gap(14)
        panel(58,"E0EFE6",true,pad=13,round=16).apply {
            icon("定位",22,pine);gap(7)
            txt(if(gps)"头盔定位有效" else "暂无有效定位",14,ink,true,1f)
            txt("查看位置  ›",13,pine,true)
            setOnClickListener { go(1) }
        }
    }
    private fun LinearLayout.location() {
        title("头盔 GPS",if(gps)"定位有效" else "无有效定位")
        panel(195,ink,pad=22).apply {
            icon("定位",33,lime);gap(16)
            txt(if(gps)"经度   "+s[6] else "等待头盔定位",20,white,true)
            gap(6)
            txt(if(gps)"纬度   "+s[7] else "实时位置已隐藏",20,white,true)
            gap(10);txt("GNSS    /    WGS-84",12,lime)
        }
        gap(16)
        if(gps) {
            (map.parent as? ViewGroup)?.removeView(map)
            addView(map,LayoutParams(-1,dp(244)))
            map.fix(s[6].toDouble(),s[7].toDouble())
            txt("© OpenStreetMap contributors  ·  ODbL  ·  FOSSGIS",12,pine).setOnClickListener {
                runCatching { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("https://www.openstreetmap.org/copyright"))) }
            }
            gap(10)
            panel(row=true).apply {
                button("−"){ map.zoom(-1) };gap(6)
                button("回到头盔",true,true) { map.retry() };gap(6)
                button("＋"){ map.zoom(1) }
            }
        }
        gap(8)
        txt("状态接收  $lastStamp  ·  仅使用头盔定位",12,muted)
        gap(14)
        panel(row=true).button("在外部地图打开",gps,true) {
            if(gps) {
                val point=s[7]+","+s[6]
                runCatching { startActivity(Intent(Intent.ACTION_VIEW,Uri.parse("geo:$point?q=$point"))) }
                    .onFailure { Toast.makeText(this@MainActivity,"没有可用地图应用",0).show() }
            }
        }
    }
    private fun LinearLayout.settings() {
        title("灯光信号",light?:"暂无数据")
        lamps()
        gap(10);txt("双闪按一次切换一次。关灯仅清除普通灯效。",12,muted)
        val can=control && extended && waitReadback.isEmpty()
        fun options(group:String,labels:List<String>,values:List<String>,selected:String?,enable:Boolean=can) {
            panel(row=true).apply {
                labels.forEachIndexed { i,label->
                    if(i>0) gap(7)
                    button(label,enable,selected==values[i]) { send(group,values[i]) }
                }
            }
            gap(8)
        }
        fun switch(group:String,index:Int) = options(group,listOf("开启","关闭"),listOf("on","off"),
            if(!extended)null else if(extensionData[index]=="1")"on" else "off")
        val enabled=control && lampExtensions
        gap(12)
        panel(row=true).button(if(light=="寻车") "寻车中 · 点击重新计时" else "寻车 · 彩虹流水 30 秒",enabled,light=="寻车") {
            send("light","find")
        }
        title("灯光亮度",when {
            acceptedBrightness.isNotEmpty() -> "上次受理 · $acceptedBrightness"
            else -> "实际档位未上报"
        })
        options("brightness",brightnessNames.values.toList(),brightnessNames.keys.toList(),
            null,enabled)
        if(radio.ready) {
            txt(if(lampExtensions)"仅本次连接启用。关灯可结束寻车。" else "固件支持寻车和亮度后，开启本次联调。",12,muted)
            gap(6)
            panel(row=true).button(if(lampExtensions)"停用扩展灯效" else "启用扩展灯效",pending==null && !radio.writing) {
                lampExtensions=!lampExtensions
                render()
            }
        }
        title("风扇",if(fresh)"实际档位  "+s[9] else "未知")
        switch("fan",3)
        options("fan",listOf("自动温控","手动调档"),listOf("auto","manual"),if(extended)extensionData[4] else null,can)
        val levels=listOf("low","mid","high")
        options("fan",listOf("低档","中档","高档"),levels,if(extended)levels[extensionData[5].toInt()-1] else null,can && extensionData[4]=="manual")
        title("蜂鸣器");switch("buzzer",6)
        title("震动马达");switch("vibration",7)
        txt(if(!unlocked)"请连接头盔并刷卡解锁。" else if(!extended)"等待扩展状态，暂不可调整设备设置。" else "关闭输出会影响头盔本地告警提醒。",13,muted)
    }
    private fun LinearLayout.device() {
        title("SmartHelmet","BLE   /   V1.2")
        panel(bg=white,pad=18).apply {
            txt(connection,21,ink,true)
            gap(10)
            txt("主控 "+(if(fresh)"在线" else "无新数据")+"    ·    扩展状态 "+(if(extended)"有效" else "未知"),14,muted)
            gap(16)
            txt("状态接收  $lastStamp    刷卡  $recentCard",12,muted)
            gap(10)
            panel(row=true).button(if(radio.ready)"断开连接" else "搜索蓝牙头盔",true,true) {
                if(radio.ready) radio.close("已断开") else search()
            }
        }
        radio.devices.forEach { (id,d)->
            gap(8);panel(row=true).button("连接  ·  $id") { radio.connect(d) }
        }
    }
    private fun render() {
        if(isFinishing || isDestroyed) return
        if(!gps && tab==1) map.reset()
        header.removeAllViews()
        header.panel(64,row=true,pad=18).apply {
            txt(if(tab==0)"骑行守护" else listOf("","头盔定位","设备控制","我的设备")[tab],23,ink,true,1f)
            txt(if(fresh)"●  主控在线" else if(radio.ready)"等待主控" else "连接设备  ›",13,pine,true).apply {
                setPadding(dp(11),dp(5),dp(11),dp(5));background=box("DDEDE4")
                setOnClickListener { go(3) }
            }
        }
        if(s.isNotEmpty() && (s[13] in listOf("SOS","COUNTDOWN") || (fresh && s[11]=="1" && s[12]!="0"))) {
            header.panel(bg=red,pad=12,round=0).apply {
                val text=when(s[13]) {
                    "SOS"->"SOS 紧急告警 · 请用头盔实体键解除"
                    "COUNTDOWN"->if(s[15]=="0")"等待头盔确认 SOS" else "跌倒倒计时 "+s[15]+" 秒 · 按头盔实体键取消"
                    else->"后方来车 · "+s[12]+" 级预警"
                }
                txt(if(fresh)text else "最近记录 · $text",15,white,true)
                if(eventPoint!="") txt("事件位置  $eventPoint",12,white)
            }
        }
        if(info.isNotEmpty()) header.txt(info,13,pine,center=true)

        // Keep the measured scroll child attached across BLE updates, including during a fling.
        val switched=renderedTab!=tab
        val key=if(tab==2) listOf(
            fresh, unlocked, light, control, s.getOrNull(9), extended,
            if(extended) extensionData.drop(3) else null, waitReadback.isEmpty(),
            lampExtensions, acceptedBrightness, radio.ready, radio.writing, pending!=null
        ) else null
        if(switched || key==null || controlsKey!=key) {
            body.removeAllViews()
            with(body) { when(tab) { 0->home();1->location();2->settings();else->device() } }
            controlsKey=key
        }
        if(!switched) return
        renderedTab=tab
        nav.removeAllViews()
        nav.apply {
            tabs.forEachIndexed { i,t->
                panel(60,w=1f).apply {
                    gravity=Gravity.CENTER
                    val c=if(i==tab) pine else muted
                    icon(t,22,c);gap(3);txt(t,12,c,i==tab)
                    setOnClickListener { go(i) }
                }
            }
        }
    }
}
