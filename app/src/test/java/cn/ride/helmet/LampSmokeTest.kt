package cn.ride.helmet

import cn.ride.helmet.domain.*
import org.junit.Assert.*
import org.junit.Test

class LampSmokeTest {
    @Test fun demo() {
        val device=LampDemo()
        assertNull(lampCommand("light","find",false,true))
        assertNull(lampCommand("brightness","low",true,false))
        val find=lampCommand("light","find",true,true)!!
        assertEquals("C,light,find",find)
        device.receive(find,0)
        for(level in listOf("high","low","mid")) {
            val cmd=lampCommand("brightness",level,true,true)!!
            assertEquals("C,brightness,$level",cmd)
            device.receive(cmd,1000)
            assertEquals(level,device.brightness)
        }
        assertEquals("SOS",device.output(3000,"SOS"))
        assertEquals("SEEK",device.output(29999,"OFF"))
        assertEquals("OFF",device.output(30000,"OFF"))
        device.receive(find,31000)
        device.receive("C,light,off",32000)
        assertEquals("OFF",device.output(32001,"OFF"))
    }
}
