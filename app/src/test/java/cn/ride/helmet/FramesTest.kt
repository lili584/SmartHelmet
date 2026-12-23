package cn.ride.helmet
import cn.ride.helmet.domain.*
import org.junit.Assert.*
import org.junit.Test

class FramesTest {
    private val row="S,0,1,34.5,56.0,1,121.234567,31.234567,12.3,2,COUNTDOWN,1,2,COUNTDOWN,7,8"
    private fun packets(s:String,seq:Int=255):List<ByteArray> {
        val pieces=s.chunked(17)
        return pieces.mapIndexed { i,v->byteArrayOf(seq.toByte(),i.toByte(),pieces.size.toByte())+v.toByteArray() }
    }
    @Test fun extensionNotifications() {
        val assembler=Assembler()
        val samples=listOf("X,1,100842,1,auto,1,1,1","X,1,,0,manual,2,0,1","X,1,100842,1,manual,3,0,0")
        samples.forEachIndexed { i,sample ->
            val frames=packets(sample,i)
            assertEquals(2,frames.size)
            val line=frames.mapNotNull { assembler.accept(it,100) }.single()
            assertEquals(sample,line)
            assertTrue(line.split(',').validX())
        }
    }
    @Test fun wrap() {
        val a=Assembler()
        for(id in listOf(255,0)) assertEquals(listOf(row),packets(row,id).mapNotNull { a.accept(it,100) })
    }
    @Test fun invalid() {
        val a=Assembler()
        val p=packets(row)
        assertTrue(listOf(0,2,3,4).mapNotNull { a.accept(p[it],0) }.isEmpty())
        assertTrue(listOf(0,1,1,2,3,4).mapNotNull { a.accept(p[it],0) }.isEmpty())
        assertTrue(p.mapIndexedNotNull { i,b->a.accept(b,i*500L) }.isEmpty())
        assertTrue(packets("a".repeat(129)).mapNotNull { a.accept(it,0) }.isEmpty())
        assertEquals("A,OK",a.accept(packets("A,OK").first(),1))
    }
    @Test fun fields() {
        assertTrue(row.split(',').validS())
        assertFalse(row.replace("121.234567","181").split(',').validS())
        assertTrue("S,1,0,34.5,56.0,0,,,,2,OFF,0,0,MONITOR,0,0".split(',').validS())
        assertTrue("X,1,,0,manual,2,0,1".split(',').validX())
        assertFalse("X,2,,0,manual,2,0,1".split(',').validX())
    }
}
