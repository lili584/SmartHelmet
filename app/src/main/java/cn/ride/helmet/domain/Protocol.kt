package cn.ride.helmet.domain

class Assembler {
    private var seq = -1
    private var next = 0
    private var total = 0
    private var start = 0L
    private val buffer = StringBuilder()
    fun clear() { seq = -1; buffer.clear() }
    fun accept(p: ByteArray, now: Long): String? {
        fun drop(): String? { clear(); return null }
        if (p.size !in 4..20) return drop()
        val number = p[0].toInt() and 255
        val index = p[1].toInt()
        val count = p[2].toInt()
        if (index == 0) {
            clear()
            start = now
            seq = number
            next = 0
            total = count
        }
        if (count !in 1..8 || count != total || index !in 0 until count ||
            index != next || number != seq || now-start > 1000 ||
            (index < count-1 && p.size != 20) || buffer.length+p.size-3 > 128) return drop()
        for (i in 3 until p.size) {
            if (p[i].toInt() !in 32..126) return drop()
            buffer.append(p[i].toInt().toChar())
        }
        next++
        if (next != total) return null
        return buffer.toString().also { clear() }
    }
}

val lights = mapOf("OFF" to "已关闭","TURN_L" to "左转","TURN_R" to "右转","HAZARD" to "双闪",
    "RADAR_1" to "一级预警","RADAR_2" to "二级预警","SOS" to "求救","COUNTDOWN" to "倒计时",
    "SEEK" to "寻车","BLUE" to "连接中","GREEN" to "测试灯")
val stages = mapOf("MONITOR" to "监测中","CONFIRM" to "确认中","CANDIDATE" to "疑似跌倒",
    "WAIT_RECOVER" to "等待恢复","COUNTDOWN" to "倒计时","SOS" to "紧急求救")
fun String.num(lo: Double, hi: Double) = takeIf { it.matches(Regex("-?[0-9]+([.][0-9]+)?")) }?.toDoubleOrNull()?.takeIf { it in lo..hi }
fun String.uint() = toLongOrNull()?.takeIf { it in 0..4294967295L }
fun List<String>.validS() = size==16 && first()=="S" && listOf(1,2,5,11).all { this[it] in listOf("0","1") } &&
    this[9].toIntOrNull() in 0..3 && this[10].isNotEmpty() && this[12].toIntOrNull() in 0..2 &&
    (this[5]=="0" || (this[6].num(-180.0,180.0)!=null && this[7].num(-90.0,90.0)!=null)) &&
    this[13].isNotEmpty() && this[14].uint()!=null && this[15].toIntOrNull() in 0..10
fun List<String>.validX() = size==8 && first()=="X" && this[1]=="1" &&
    (this[2].isEmpty() || (this[2].uint()?:0)>0) && listOf(3,6,7).all { this[it] in listOf("0","1") } &&
    this[4] in listOf("auto","manual") && this[5] in listOf("1","2","3")

