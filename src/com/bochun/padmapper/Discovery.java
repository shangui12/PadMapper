package com.bochun.padmapper;
import android.content.*;
import android.net.nsd.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.function.IntConsumer;
final class Discovery implements NsdManager.DiscoveryListener,AutoCloseable {
    final Context c;
    final NsdManager manager;
    final IntConsumer callback;
    final String type;
    final Map<String,NsdManager.ServiceInfoCallback> watching=new HashMap<>();
    volatile boolean closed;
    String current;
    Discovery(Context ctx,boolean pairing,IntConsumer notify){
        c=ctx;callback=notify;manager=c.getSystemService(NsdManager.class);
        type=pairing?"_adb-tls-pairing._tcp":"_adb-tls-connect._tcp";
    }
    void start(){manager.discoverServices(type,NsdManager.PROTOCOL_DNS_SD,this);}
    public void onDiscoveryStarted(String t){}
    public void onDiscoveryStopped(String t){}
    public void onStartDiscoveryFailed(String t,int e){if(!closed)callback.accept(-1);}
    public void onStopDiscoveryFailed(String t,int e){}
    static boolean local(NsdServiceInfo i){
        for(InetAddress a:i.getHostAddresses())try{
            if(a.isLoopbackAddress()||NetworkInterface.getByInetAddress(a)!=null)return true;
        }catch(Exception ignored){}
        return false;
    }
    public void onServiceFound(NsdServiceInfo i){
        String id=i.getServiceName();
        if(closed||watching.containsKey(id)||watching.size()>=8)return;
        NsdManager.ServiceInfoCallback cb=new NsdManager.ServiceInfoCallback(){
            public void onServiceInfoCallbackRegistrationFailed(int code){watching.remove(id);}
            public void onServiceInfoCallbackUnregistered(){}
            public void onServiceLost(){lost(id);}
            public void onServiceUpdated(NsdServiceInfo info){
                if(!closed&&watching.get(id)==this&&info.getPort()>1023&&local(info)){
                    current=id;callback.accept(info.getPort());
                }
            }
        };
        watching.put(id,cb);
        try{manager.registerServiceInfoCallback(i,c.getMainExecutor(),cb);}
        catch(Exception ex){watching.remove(id);}
    }
    private void lost(String id){
        if(!closed&&id.equals(current)){current=null;callback.accept(0);}
    }
    public void onServiceLost(NsdServiceInfo i){
        String id=i.getServiceName();lost(id);
        NsdManager.ServiceInfoCallback cb=watching.remove(id);
        if(cb!=null)try{manager.unregisterServiceInfoCallback(cb);}catch(Exception ignored){}
    }
    public void close(){
        closed=true;
        c.getMainExecutor().execute(()->{
            try{manager.stopServiceDiscovery(this);}catch(Exception ignored){}
            for(NsdManager.ServiceInfoCallback cb:watching.values())
                try{manager.unregisterServiceInfoCallback(cb);}catch(Exception ignored){}
            watching.clear();
        });
    }
    static int connection(Context c)throws Exception{
        ArrayBlockingQueue<Integer> q=new ArrayBlockingQueue<>(1);
        try(Discovery d=new Discovery(c,false,p->{if(p>0)q.offer(p);})){
            d.start();Integer port=q.poll(12,TimeUnit.SECONDS);
            if(port==null)throw new java.io.IOException("discovery");
            return port;
        }
    }
}
