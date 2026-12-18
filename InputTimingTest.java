package com.bochun.padmapper;
import org.junit.Test;
import static org.junit.Assert.*;
public class InputTimingTest {
    @Test public void rejectsBacklogWithoutPoisoningFreshInput(){
        InputTiming t=new InputTiming();
        assertFalse(t.accepts(true,100,1000));
        assertTrue(t.accepts(true,990,1000));
        assertFalse(t.accepts(true,980,1000));
        assertTrue(t.accepts(false,980,1000));
        assertTrue(t.accepts(true,990,1001));
        assertFalse(t.accepts(true,9000,1001));
    }
    @Test public void triggersUseOneSourceAndKeepHysteresis(){
        assertFalse(InputTiming.triggerDown(true,0,false,true));
        assertTrue(InputTiming.triggerDown(true,1,false,false));
        assertTrue(InputTiming.triggerDown(true,.4f,true,false));
        assertFalse(InputTiming.triggerDown(true,.1f,true,true));
        assertTrue(InputTiming.triggerDown(false,0,false,true));
        assertFalse(InputTiming.triggerDown(false,1,true,false));
    }
}
