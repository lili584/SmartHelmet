package cn.ride.helmet.domain

/** The same command strings go to the demo or BLE. Clock is supplied by the caller. */
class LampDemo {
    var brightness="mid"
        private set
    private var manual="OFF"
    private var turnUntil=0L
    private var seekUntil=0L

    fun receive(command:String, now:Long) {
        when(command) {
            "C,light,find" -> seekUntil=now+30000
            "C,light,left","C,light,right" -> {
                manual=if(command.endsWith("left")) "TURN_L" else "TURN_R"
                turnUntil=now+30000
            }
            "C,light,hazard" -> manual=if(manual=="HAZARD") "OFF" else "HAZARD"
            "C,light,off" -> { manual="OFF"; seekUntil=0 }
            else -> if(command.startsWith("C,brightness,")) {
                val level=command.substringAfterLast(',')
                if(level in brightnessNames) brightness=level
            }
        }
    }

    fun output(now:Long, safety:String):String {
        if(manual.startsWith("TURN_") && now>=turnUntil) manual="OFF"
        return when {
            safety in listOf("SOS","COUNTDOWN","RADAR_2") -> safety
            manual!="OFF" -> manual
            safety=="RADAR_1" -> safety
            now<seekUntil -> "SEEK"
            else -> "OFF"
        }
    }
}
