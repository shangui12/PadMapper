package com.bochun.padmapper;

import org.junit.Test;
import static org.junit.Assert.*;

public class DiagnosticsTest {
    @Test public void disabledDoesNotRecordAndStopFreezesSnapshot() {
        Diagnostics d=new Diagnostics();
        d.log(0,"not recorded");
        d.begin(20);
        d.log(25,"test");
        d.end(28);
        d.log(29,"not recorded");
        assertTrue(d.snapshot().contains("+5ms test"));
        assertFalse(d.snapshot().contains("not recorded"));
        assertFalse(d.enabled);
    }
    @Test public void retainsOnlyRecentLinesAndClearsBetweenSessions() {
        Diagnostics d=new Diagnostics();d.begin(0);
        for(int i=0;i<300;i++)d.log(i,"sample-"+i+";");
        assertFalse(d.snapshot().contains("sample-139;"));
        assertTrue(d.snapshot().contains("sample-140;"));
        assertTrue(d.snapshot().contains("sample-299;"));
        d.motionInput.add(50);
        d.dragMoves++;
        d.begin(500);
        assertFalse(d.snapshot().contains("sample-"));
        assertEquals(0,d.motionInput.n);
        assertEquals(0,d.dragMoves);
    }
    @Test public void computesLatencyStatisticsAndClampsNegativeClockDifferences() {
        Diagnostics.Metric m=new Diagnostics.Metric();
        m.add(-7);m.add(10);m.add(32);
        assertEquals(3,m.n);assertEquals(42,m.sum);assertEquals(32,m.max);assertEquals(1,m.over32);
        assertTrue(m.text().contains("14ms"));
    }
}
