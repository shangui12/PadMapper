package com.bochun.padmapper;
import java.net.*;
import android.os.*;
import android.content.Context;
import java.io.*;
import java.util.concurrent.*;
final class LocalInput {
    static volatile String state="未激活";
    static volatile boolean busy;
    private static volatile Socket channel;
    private static volatile Wireless session;
    private static DataInputStream input;
    private static DataOutputStream output;

    private static final Handler ui=new Handler(Looper.getMainLooper());
    static boolean ready(){return channel!=null;}
    private static void connect(Wireless adb,Context c,int port)throws Exception{
        byte[] key=Handshake.random();
        try(ServerSocket listener=Handshake.listener()){
            adb.launch(c,port,listener.getLocalPort(),key);
            long end=SystemClock.elapsedRealtime()+9000;
            while(SystemClock.elapsedRealtime()<end){
                listener.setSoTimeout((int)Math.max(1,end-SystemClock.elapsedRealtime()));
                Socket s=listener.accept();
                try{
                    Handshake.verify(s,key,true);
                    s.setSoTimeout(4500);
                    DataInputStream in=new DataInputStream(s.getInputStream());
                    if(in.readInt()!=InputBridge.HELLO)throw new IOException();
                    s.setSoTimeout(1500);
                    synchronized(LocalInput.class){
                        input=in;output=new DataOutputStream(s.getOutputStream());session=adb;channel=s;
                    }
                    android.util.Log.i("PadMapperStage","BRIDGE_READY");
                    return;
                }catch(SecurityException|IOException e){
                    android.util.Log.w("PadMapperStage","BRIDGE_HANDSHAKE "+e.getClass().getSimpleName());
                    s.close();
                }
            }
            throw new IOException();
        }
    }
    private static synchronized int packet(byte[] data)throws IOException{
        if(channel==null)throw new IOException();
        try{
            output.write(data);return input.readInt();
        }catch(IOException e){drop();throw e;}
    }
    static synchronized void drop(){
        if(channel!=null)try{channel.close();}catch(Exception ignored){}
        Wireless old=session;session=null;
        channel=null;input=null;output=null;
        if(old!=null)new Thread(()->{try{old.disconnect();}catch(Exception ignored){}},"PadMapper-Disconnect").start();
        state="未激活";
    }
    static int open()throws IOException{return packet(new byte[]{InputBridge.OPEN});}
    static void stop(){if(ready())try{packet(new byte[]{InputBridge.CLOSE});}catch(Exception ignored){}}
    static int report(int x,int y,int wheel,int buttons,int[] keys)throws IOException{
        ByteArrayOutputStream buf=new ByteArrayOutputStream(24);
        DataOutputStream o=new DataOutputStream(buf);
        o.writeByte(InputBridge.REPORT);o.writeShort(x);o.writeShort(y);o.writeShort(wheel);
        o.writeByte(buttons);o.writeByte(keys==null?-1:keys.length);
        if(keys!=null)for(int k:keys)o.writeByte(k);
        return packet(buf.toByteArray());
    }
    static void activate(Context ctx,int pairPort,String pin,int connectPort,boolean start){
        if(busy)return;

        if(ready()){if(start&&MapperService.current!=null)MapperService.current.start();return;}
        Context c=ctx.getApplicationContext();
        state=pin.isEmpty()?"正在连接本机无线调试…":"正在配对…";busy=true;
        new Thread(()->{
            boolean paired=pin.isEmpty();String stage="本机身份初始化";
            Wireless adb=null;
            try{
                adb=new Wireless(c);
                if(!paired){
                    stage="配对握手";adb.enroll(c,pairPort,pin);paired=true;
                    c.getSharedPreferences("local",0).edit().putBoolean("paired",true).apply();
                    state="配对成功，正在连接…";
                }
                if(!ready()){
                    stage="寻找连接服务";
                    if(connectPort==0){
                        int found=Discovery.connection(c);
                        stage="启动本机服务";connect(adb,c,found);
                    }else{stage="启动本机服务";connect(adb,c,connectPort);}
                    state="正在启动键鼠服务…";

                }
                if(!ready())state="启动超时，请重试激活";
            }catch(Throwable e){
                if(!ready()){
                    String hint=!paired?"请重新打开配对窗口并使用新码":"请开启无线调试，点启动映射重试";
                    state=stage+"失败 · "+e.getClass().getSimpleName()+"。"+hint;
                    StackTraceElement[] trace=e.getStackTrace();
                    android.util.Log.w("PadMapperStage",stage+" "+e.getClass().getSimpleName()+" "+(trace.length>0?trace[0].toString():""));
                }
            }finally{
                if(adb!=null&&adb!=session)try{adb.disconnect();}catch(Exception ignored){}
                busy=false;
                if(ready()){
                    state="键鼠服务已就绪";
                    if(start)ui.post(()->{if(MapperService.current!=null)MapperService.current.start();});
                }
            }
        },"PadMapper-Activation").start();
    }
}
