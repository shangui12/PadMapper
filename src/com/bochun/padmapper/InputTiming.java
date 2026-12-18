package com.bochun.padmapper;

/** Guard each ordered input stream against queued and out-of-order reports. */
final class InputTiming {
    static final long MAX_AGE_MS=180;
    private long key=-1,motion=-1;
    boolean accepts(boolean isMotion,long eventMs,long nowMs){
        long last=isMotion?motion:key;
        if(eventMs<=0||eventMs<last||nowMs-eventMs>MAX_AGE_MS||eventMs-nowMs>32)return false;
        if(isMotion)motion=eventMs; else key=eventMs;
        return true;
    }
    void reset(){key=motion=-1;}
    static boolean triggerDown(boolean hasAxis,float axis,boolean wasDown,boolean keyHeld) {
        return hasAxis ? axis>=(wasDown?.33f:.49f) : keyHeld;
    }
}
