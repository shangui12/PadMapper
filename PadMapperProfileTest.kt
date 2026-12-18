package com.zyz4.gkme

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.hypot

class PadMapperProfileTest {
    @Test fun answerButtonsIndependentOfShoulders() {
        val c=DirectionCycle()
        assertEquals(20,c.key(6,true,0))
        assertEquals(20,c.key(6,true,100))
        assertEquals(20,c.key(4,true,110))
        assertEquals(8,c.key(7,true,120))
        assertEquals(8,c.key(5,true,130))
        for(i in 4..7) c.key(i,false,150)
        assertEquals(44,c.key(6,true,200))
        assertEquals(44,c.key(7,true,250))
        c.key(6,false,300)
        assertEquals(20,c.key(6,true,350))
        c.key(6,false,400)
        assertEquals(20,c.key(6,true,8351))
    }
    @Test fun shoulderCycles() {
        val c=DirectionCycle()
        assertEquals(20,c.key(4,true,100))
        assertEquals(8,c.key(5,true,101))
        assertEquals(20,c.key(4,true,102))
        for(i in 4..5) c.key(i,false,120)
        assertEquals(44,c.key(4,true,8100))
        assertEquals(8,c.key(5,true,8102))
        c.key(4,false,8103)
        assertEquals(20,c.key(4,true,8104))
        c.key(5,false,8105)
        assertEquals(44,c.key(5,true,8106))
    }
    @Test fun horizontalKeysAndRelease() {
        val r=StickRamp()
        assertEquals(0,r.leftKey(-0.5f,0f))
        assertEquals(13,r.leftKey(-0.7f,0.3f))
        assertEquals(0f,r.vertical(-0.7f,0.3f),0f)
        r.reset() // centering the right stick should not affect the left
        assertEquals(13,r.leftKey(-0.4f,0f))
        assertEquals(14,r.leftKey(0.9f,0f))
        assertEquals(0,r.leftKey(0.3f,0f))
        assertEquals(0,r.leftKey(0.6f,0.8f))
        assertEquals(0.8f,r.vertical(0.6f,0.8f),0f)
        assertEquals(14,r.leftKey(1f,0f))
        assertEquals(0,r.leftKey(0f,0f))
    }
    @Test fun progressiveWheel() {
        val r=StickRamp()
        fun rate(y:Float) = -r.scroll(y,0.01f)/1.2f
        assertEquals(1.6875f,rate(0.30f),0.001f)
        assertEquals(7.1875f,rate(0.50f),0.001f)
        assertEquals(25.75f,rate(0.80f),0.001f)
        assertEquals(45f,rate(1.1f),0.001f)
        var last=0f
        for(i in 0..100) {
            val y=i/100f
            assertTrue(rate(y)>=last)
            assertEquals(-rate(y),rate(-y),0.001f)
            last=rate(y)
        }
        assertEquals(0f,rate(0f),0f)
    }
    @Test fun wheelSpeed() {
        val r=StickRamp()
        assertEquals(0f,r.scroll(0.2f,0.02f),0f)
        assertEquals(-108f,r.scroll(1f,0.02f),0.001f)
        assertEquals(240f,r.scroll(-1f,1f),0.001f)
    }

    @Test fun sameDirectionCyclesWithoutRepeatWhileHeld() {
        val c = DirectionCycle()
        assertEquals(0x1e, c.key(0, true, 1000))
        assertEquals(0x1e, c.key(0, true, 1050))
        assertEquals(0, c.key(0, false, 1100))
        assertEquals(0x2c, c.key(0, true, 1200))
        assertEquals(0, c.key(0, false, 1300))
        assertEquals(0x1e, c.key(0, true, 1500))
    }

    @Test fun cyclesAreIndependentAndExpire() {
        val c = DirectionCycle()
        for (i in 0..3) {
            assertEquals(0x1e + i, c.key(i, true, 500))
            c.key(i, false, 510)
        }
        assertEquals(0x2c, c.key(2, true, 8400))
        assertEquals(0x1f, c.key(1, true, 8501))
        c.reset()
        assertEquals(0x20, c.key(2, true, 8510))
    }

    @Test fun smoothRampAndReverseWithoutSpeedKick() {
        val s = StickRamp()
        val first = s.delta(1f, 0f, 0.01f, 1f).first
        repeat(24) { assertEquals(first, s.delta(1f, 0f, 0.01f, 1f).first, 0.0001f) }
        val nearStart = s.delta(1f, 0f, 0.01f, 1f).first
        assertTrue(nearStart - first < 0.01f)
        repeat(54) { s.delta(1f, 0f, 0.01f, 1f) }
        assertTrue(s.delta(1f, 0f, 0.01f, 1f).first > first * 3)
        assertEquals(-first, s.delta(-1f, 0f, 0.01f, 1f).first, 0.001f)
    }

    @Test fun centeredDeadZoneAndDiagonalPreserved() {
        val s = StickRamp()
        val (x0, y0) = s.delta(0.1f, 0.1f, 0.01f, 1f)
        assertEquals(0f, hypot(x0, y0), 0f)
        val (x, y) = s.delta(0.7071f, -0.7071f, 0.01f, 1f)
        assertTrue(x > 0 && y < 0)
        assertEquals(x, -y, 0.001f)
    }
}

