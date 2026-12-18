package com.bochun.padmapper;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.AccessibilityServiceInfo;
import android.hardware.input.InputManager;
import android.os.*;
import android.view.*;
import android.view.accessibility.AccessibilityEvent;
import com.zyz4.gkme.DirectionCycle;
import com.zyz4.gkme.StickRamp;
import java.util.*;
import java.util.concurrent.*;
import kotlin.Pair;

public final class MapperService extends AccessibilityService implements InputManager.InputDeviceListener {
    static MapperService current;
    static final Diagnostics DIAG=new Diagnostics();
    private long lastAxisLog=-1000,lastTickLog=-1000,lastDropLog=-1000,lastFresh=-1;
    private boolean hasLT,hasRT;
    private final InputTiming timing=new InputTiming();
    private boolean acceptTime(boolean motion,long t){
        long now=SystemClock.uptimeMillis(), age=now-t;
        if(DIAG.enabled)(motion?DIAG.motionInput:DIAG.keyInput).add(age);
        if(timing.accepts(motion,t,now)){lastFresh=now;return true;}
        if(DIAG.enabled){
            if(motion)DIAG.droppedMotion++;else DIAG.droppedKey++;
            if(now-lastDropLog>=500){log("未重放异常事件："+(motion?"摇杆":"按键")+" 时间差 "+age+"ms");lastDropLog=now;}
        }
        if(lastFresh>=0&&now-lastFresh>InputTiming.MAX_AGE_MS){
            pressed.clear();Arrays.fill(hats,false);cycles.reset();ramp.reset();ramp.resetLeft();leftUsage=0;
            rx=ry=ly=lt=rt=fx=fy=fw=0;lDown=rDown=false;mouseButtons=0;lastFresh=-1;
            send(0,0,0,new int[0]);
        }
        return false;
    }
    private float[] priorAxes;
    private static final int[] TA={MotionEvent.AXIS_LTRIGGER,MotionEvent.AXIS_RTRIGGER,MotionEvent.AXIS_BRAKE,MotionEvent.AXIS_GAS};
    private void log(String message){DIAG.log(SystemClock.uptimeMillis(),message);}
    void beginDiagnostics(){
        DIAG.begin(SystemClock.uptimeMillis());priorAxes=null;lastAxisLog=lastTickLog=lastDropLog=-1000;
        log("当前映射："+(running?"已启动":"未启动"));
        if(selected!=-1)logDevice(InputDevice.getDevice(selected));
    }
    private void logDevice(InputDevice d){
        if(!DIAG.enabled||d==null)return;
        StringBuilder b=new StringBuilder("手柄输入源 0x").append(Integer.toHexString(d.getSources()));
        for(InputDevice.MotionRange r:d.getMotionRanges())
            b.append(" ").append(MotionEvent.axisToString(r.getAxis())).append("[")
             .append(r.getMin()).append(",").append(r.getMax()).append("]");
        log(b.toString());
    }
    private void recordAxes(MotionEvent e,long now){
        if(!DIAG.enabled||now-lastAxisLog<50)return;
        boolean changed=priorAxes==null;
        if(!changed)for(int i=0;i<TA.length;i++){
            float value=e.getAxisValue(TA[i]);
            if(Math.abs(value-priorAxes[i])>=0.04f||value==0&&priorAxes[i]!=0)changed=true;
        }
        if(!changed)return;
        if(priorAxes==null)priorAxes=new float[TA.length];
        for(int i=0;i<TA.length;i++)priorAxes[i]=e.getAxisValue(TA[i]);
        lastAxisLog=now;
        log("扳机轴 LT/RT/BRAKE/GAS "+Arrays.toString(priorAxes)+" 批次="+e.getHistorySize());
    }
    String status="未启动";
    int keyCount, motionCount;
    private final Handler h=new Handler(Looper.getMainLooper());
    private final DirectionCycle cycles=new DirectionCycle();
    private final StickRamp ramp=new StickRamp();
    private final Set<Integer> pressed=new HashSet<>();
    private final boolean[] hats=new boolean[4];
    private boolean running,starting;
    private volatile int runEpoch;
    private static final ExecutorService bridgeIo=new ThreadPoolExecutor(1,1,0L,TimeUnit.MILLISECONDS,
        new ArrayBlockingQueue<>(64),task->new Thread(task,"PadMapper-InputIO"));
    boolean starting(){return starting;}
    private int selected=-1, mouseButtons, sentButtons;
    private int[] sentKeys={};
    private int leftUsage;
    private float rx,ry,ly,lt,rt, fx,fy,fw;
    private boolean lDown,rDown;
    private long lastTick;
    private final Runnable ticker=new Runnable(){
        @Override public void run(){
            if(!running)return;
            long now=SystemClock.uptimeMillis();
            float dt=(now-lastTick)/1000f;
            lastTick=now;
            if(DIAG.enabled&&(rx*rx+ry*ry>.168f*.168f||Math.abs(ly)>.20f)){
                long gap=Math.round(dt*1000f);
                DIAG.tick.add(gap);
                if(gap>=32&&now-lastTickLog>=500){log("活动时调度间隔 "+gap+"ms");lastTickLog=now;}
            }
            Pair<Float,Float> delta=ramp.delta(rx,ry,dt,1f);
            if(delta.getFirst()==0f&&delta.getSecond()==0f){fx=fy=0;}
            fx+=delta.getFirst();fy+=delta.getSecond();
            fw+=ramp.scroll(ly,dt);
            int x=(int)fx,y=(int)fy,w=(int)fw;
            fx-=x;fy-=y;fw-=w;
            if(x!=0||y!=0||w!=0) send(x,y,w,null);
            if(running)h.postDelayed(this,12);
        }
    };

    @Override public void onServiceConnected(){
        current=this;
        ((InputManager)getSystemService(INPUT_SERVICE)).registerInputDeviceListener(this,h);
        configure(false);
    }
    boolean active(){return running;}
    private void configure(boolean on){
        AccessibilityServiceInfo cfg=getServiceInfo();
        if(cfg==null)return;
        cfg.setMotionEventSources(on ? InputDevice.SOURCE_JOYSTICK : 0);
        int flag=AccessibilityServiceInfo.FLAG_REQUEST_FILTER_KEY_EVENTS;
        cfg.flags=on ? cfg.flags|flag : cfg.flags&~flag;
        setServiceInfo(cfg);
    }
    void start(){
        if(running||starting)return;
        final int epoch=++runEpoch;
        starting=true;status="正在创建虚拟键鼠…";
        bridgeIo.execute(()->{
            if(epoch!=runEpoch)return;
            try{
                final int code=LocalInput.open();
                android.util.Log.i("PadMapperStage","INPUT_OPEN "+code);
                h.post(()->{
                    if(epoch!=runEpoch||current!=this)return;
                    starting=false;
                    if(code!=0){stop("无法创建虚拟键鼠（"+code+"）");return;}
                    try{
                        configure(true);
                        running=true;keyCount=motionCount=0;lastTick=SystemClock.uptimeMillis();
                        status="映射运行中，等候手柄输入";log("虚拟键鼠已创建");
                        android.util.Log.i("PadMapperStage","MAPPING_STARTED");h.post(ticker);
                    }catch(RuntimeException ex){
                        android.util.Log.w("PadMapperStage","ACCESSIBILITY_CONFIG "+ex.getClass().getSimpleName());
                        stop("无法开启无障碍手柄输入（"+ex.getClass().getSimpleName()+"）");
                    }
                });
            }catch(Exception ex){
                android.util.Log.w("PadMapperStage","INPUT_OPEN "+ex.getClass().getSimpleName());
                h.post(()->{if(epoch==runEpoch)stop("无法启动虚拟键鼠（"+ex.getClass().getSimpleName()+"）");});
            }
        });
    }
    void stop(String why){
        log(why);++runEpoch;running=false;starting=false;
        try{configure(false);}catch(RuntimeException ex){android.util.Log.w("PadMapperStage","ACCESSIBILITY_STOP "+ex.getClass().getSimpleName());}
        h.removeCallbacks(ticker);
        ((ThreadPoolExecutor)bridgeIo).getQueue().clear();
        bridgeIo.execute(LocalInput::stop);
        clearPad();status=why;
    }
    private void send(int x,int y,int wheel,int[] keys){
        if(!running)return;
        final boolean changed=keys!=null&&!Arrays.equals(sentKeys,keys);
        if(!changed&&mouseButtons==sentButtons&&x==0&&y==0&&wheel==0)return;
        final int buttons=mouseButtons, edges=buttons^sentButtons,epoch=runEpoch;
        final long before=SystemClock.uptimeMillis();
        final boolean diag=DIAG.enabled;
        try{
            bridgeIo.execute(()->{
                if(epoch!=runEpoch)return;
                try{
                    int code=LocalInput.report(x,y,wheel,buttons,changed?keys:null);
                    if(code!=0)throw new java.io.IOException("write result "+code);
                    if(diag){
                        long took=SystemClock.uptimeMillis()-before;
                        h.post(()->{
                            if(!DIAG.enabled||epoch!=runEpoch)return;
                            DIAG.send.add(took);
                            if(x!=0||y!=0){DIAG.mouseMoves++;if((buttons&1)!=0)DIAG.dragMoves++;}
                            if((edges&1)!=0)DIAG.leftEdges++;
                            if((edges&2)!=0)DIAG.rightEdges++;
                            if(edges!=0)log("鼠标写入成功：左键="+((buttons&1)!=0)+" 右键="+((buttons&2)!=0)+" ("+took+"ms)");
                        });
                    }
                }catch(Exception ex){
                    android.util.Log.w("PadMapperStage","INPUT_WRITE "+ex.getClass().getSimpleName());
                    h.post(()->{if(epoch==runEpoch){if(diag)DIAG.errors++;stop("映射已暂停：无法发送虚拟输入");}});
                }
            });
            if(changed)sentKeys=keys;sentButtons=buttons;
        }catch(RejectedExecutionException ex){stop("映射已暂停：键鼠服务响应过慢");}
    }
    private boolean accepts(InputDevice d,int source){
        if(!running||d==null||d.isVirtual())return false;
        int ss=d.getSources();
        boolean isPad=(ss&InputDevice.SOURCE_JOYSTICK)==InputDevice.SOURCE_JOYSTICK ||
                (ss&InputDevice.SOURCE_GAMEPAD)==InputDevice.SOURCE_GAMEPAD;
        boolean isPadEvent=(source&InputDevice.SOURCE_JOYSTICK)==InputDevice.SOURCE_JOYSTICK ||
                (source&InputDevice.SOURCE_GAMEPAD)==InputDevice.SOURCE_GAMEPAD ||
                (source&InputDevice.SOURCE_DPAD)==InputDevice.SOURCE_DPAD;
        if(!isPad||!isPadEvent)return false;
        if(selected==-1){
            selected=d.getId();status="已接管手柄："+d.getName();
            hasLT=d.getMotionRange(MotionEvent.AXIS_LTRIGGER)!=null||d.getMotionRange(MotionEvent.AXIS_BRAKE)!=null;
            hasRT=d.getMotionRange(MotionEvent.AXIS_RTRIGGER)!=null||d.getMotionRange(MotionEvent.AXIS_GAS)!=null;
            logDevice(d);log("扳机信号：LT="+(hasLT?"轴":"按键")+" RT="+(hasRT?"轴":"按键"));
        }
        return selected==d.getId();
    }
    private static final int[] D={KeyEvent.KEYCODE_DPAD_UP,KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_DPAD_RIGHT,KeyEvent.KEYCODE_DPAD_DOWN};
    private static final int[] K={KeyEvent.KEYCODE_BUTTON_A,KeyEvent.KEYCODE_BUTTON_B,KeyEvent.KEYCODE_BUTTON_X,KeyEvent.KEYCODE_BUTTON_Y,KeyEvent.KEYCODE_BUTTON_L1,KeyEvent.KEYCODE_BUTTON_R1};
    private static final int[] CYCLE_KEYS={KeyEvent.KEYCODE_BUTTON_L1,KeyEvent.KEYCODE_BUTTON_R1,KeyEvent.KEYCODE_BUTTON_X,KeyEvent.KEYCODE_BUTTON_Y};
    private boolean known(int key){
        for(int k:D)if(k==key)return true;
        for(int k:K)if(k==key)return true;
        return key==KeyEvent.KEYCODE_BUTTON_L2 || key==KeyEvent.KEYCODE_BUTTON_R2 ||
            key==KeyEvent.KEYCODE_BUTTON_THUMBR || key==KeyEvent.KEYCODE_BUTTON_SELECT ||
            key==KeyEvent.KEYCODE_BUTTON_START;
    }
    @Override protected boolean onKeyEvent(KeyEvent e){
        int k=e.getKeyCode();
        boolean trigger=(k==KeyEvent.KEYCODE_BUTTON_L2||k==KeyEvent.KEYCODE_BUTTON_R2);
        boolean accepted=known(k)&&accepts(e.getDevice(),e.getSource());
        if(DIAG.enabled&&running&&trigger&&e.getRepeatCount()==0)
            log("扳机按键 "+(k==KeyEvent.KEYCODE_BUTTON_L2?"LT":"RT")+" action="+e.getAction()+" 接受="+accepted);
        if(!accepted)return false;
        if(!acceptTime(false,e.getEventTime()))return true;
        if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0){
            keyCount++;
            if(pressed.add(k) && k==KeyEvent.KEYCODE_BUTTON_B){
                if(!performGlobalAction(GLOBAL_ACTION_BACK))log("系统返回请求失败");
            }
        }else if(e.getAction()==KeyEvent.ACTION_UP){pressed.remove(k);}
        if(pressed.contains(KeyEvent.KEYCODE_BUTTON_SELECT)&&pressed.contains(KeyEvent.KEYCODE_BUTTON_START)){
            stop("已用手柄快捷键暂停");return true;
        }
        flushButtons();
        return true;
    }
    private float axis(MotionEvent e,int code){
        return e.getAxisValue(code);
    }
    private boolean hasAxis(MotionEvent e,int code){
        return e.getDevice().getMotionRange(code,e.getSource())!=null;
    }
    @Override public void onMotionEvent(MotionEvent e){
        if(!accepts(e.getDevice(),e.getSource()))return;
        if(!acceptTime(true,e.getEventTime()))return;
        motionCount++;
        if(DIAG.enabled)recordAxes(e,SystemClock.uptimeMillis());
        boolean zr=hasAxis(e,MotionEvent.AXIS_Z)&&hasAxis(e,MotionEvent.AXIS_RZ);
        rx=axis(e,zr?MotionEvent.AXIS_Z:MotionEvent.AXIS_RX);
        ry=axis(e,zr?MotionEvent.AXIS_RZ:MotionEvent.AXIS_RY);
        float lx=axis(e,MotionEvent.AXIS_X), rawY=axis(e,MotionEvent.AXIS_Y);
        leftUsage=ramp.leftKey(lx,rawY);
        ly=ramp.vertical(lx,rawY);
        if(ly==0)fw=0;
        lt=Math.max(axis(e,MotionEvent.AXIS_LTRIGGER),axis(e,MotionEvent.AXIS_BRAKE));
        rt=Math.max(axis(e,MotionEvent.AXIS_RTRIGGER),axis(e,MotionEvent.AXIS_GAS));
        float hx=axis(e,MotionEvent.AXIS_HAT_X),hy=axis(e,MotionEvent.AXIS_HAT_Y);
        hats[0]=hy<-.5f;hats[1]=hx<-.5f;hats[2]=hx>.5f;hats[3]=hy>.5f;
        flushButtons();
    }
    private void flushButtons(){
        boolean prevL=lDown, prevR=rDown;
        lDown=InputTiming.triggerDown(hasLT,lt,lDown,pressed.contains(KeyEvent.KEYCODE_BUTTON_L2));
        rDown=InputTiming.triggerDown(hasRT,rt,rDown,pressed.contains(KeyEvent.KEYCODE_BUTTON_R2));
        if(DIAG.enabled&&(prevL!=lDown||prevR!=rDown))
            log("扳机映射 LT="+lDown+" RT="+rDown+" 轴 LT="+lt+" RT="+rt);
        mouseButtons=(rDown||pressed.contains(KeyEvent.KEYCODE_BUTTON_THUMBR)?1:0)|(lDown?2:0);
        SortedSet<Integer> out=new TreeSet<>();
        if(leftUsage!=0)out.add(leftUsage);
        long now=SystemClock.elapsedRealtime();
        for(int i=0;i<D.length;i++){
            int usage=cycles.key(i,hats[i]||pressed.contains(D[i]),now);
            if(usage!=0)out.add(usage);
        }
        if(pressed.contains(KeyEvent.KEYCODE_BUTTON_A))out.add(0x2c);
        for(int i=0;i<CYCLE_KEYS.length;i++){
            int usage=cycles.key(4+i,pressed.contains(CYCLE_KEYS[i]),now);
            if(usage!=0)out.add(usage);
        }
        int[] keys=new int[out.size()];int i=0;
        for(int x:out)keys[i++]=x;
        send(0,0,0,keys);
    }
    private void clearPad(){
        selected=-1;hasLT=hasRT=false;lastFresh=-1;priorAxes=null;timing.reset();pressed.clear();Arrays.fill(hats,false);cycles.reset();ramp.reset();ramp.resetLeft();leftUsage=0;
        rx=ry=ly=lt=rt=fx=fy=fw=0;lDown=rDown=false;mouseButtons=sentButtons=0;sentKeys=new int[0];
    }
    @Override public void onInputDeviceRemoved(int i){
        if(i!=selected)return;
        mouseButtons=0;
        send(0,0,0,new int[0]);
        clearPad();
        status="手柄已断开，等待重连";log(status);
    }
    @Override public void onInputDeviceAdded(int i){}
    @Override public void onInputDeviceChanged(int i){}
    @Override public void onAccessibilityEvent(AccessibilityEvent e){}
    @Override public void onInterrupt(){stop("已暂停");}
    @Override public void onDestroy(){
        if(current==this)current=null;
        ((InputManager)getSystemService(INPUT_SERVICE)).unregisterInputDeviceListener(this);
        stop("已退出");super.onDestroy();
    }
}