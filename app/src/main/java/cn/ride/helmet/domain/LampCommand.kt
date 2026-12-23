package cn.ride.helmet.domain

val brightnessNames = linkedMapOf("low" to "低档","mid" to "中档","high" to "高档")

fun lampCommand(group:String, value:String, unlocked:Boolean, extensions:Boolean):String? {
    if (!unlocked) return null
    val supported = when(group) {
        "light" -> value in listOf("left","right","hazard","off") || (extensions && value=="find")
        "brightness" -> extensions && value in brightnessNames
        else -> false
    }
    return if(supported) "C,$group,$value" else null
}
