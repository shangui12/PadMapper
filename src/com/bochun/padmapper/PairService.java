package com.bochun.padmapper;
import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
public final class PairService extends Service {
    static final String CHANNEL="padmapper_pair",PIN="code",REPLY="com.bochun.padmapper.PAIR";
    static final int ID=700;
    private final Handler h=new Handler(Looper.getMainLooper());
    private Discovery discovery;
    private NotificationManager nm;
    private int port;
    private boolean working;
    private String session;
    public IBinder onBind(Intent i){return null;}
    public void onCreate(){
        super.onCreate();nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(CHANNEL,"无线配对",NotificationManager.IMPORTANCE_HIGH));
    }
    private Notification build(String title,String body,boolean reply,boolean ongoing){
        Intent open=ongoing&&!working?new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS):new Intent(this,MapperActivity.class);
        Notification.Builder b=new Notification.Builder(this,CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setVisibility(Notification.VISIBILITY_SECRET).setOngoing(ongoing).setAutoCancel(!ongoing)
            .setContentTitle(title).setContentText(body).setStyle(new Notification.BigTextStyle().bigText(body))
            .setContentIntent(PendingIntent.getActivity(this,1,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT));
        if(reply){
            Intent intent=new Intent(this,PairService.class).setAction(REPLY).putExtra("session",session);
            PendingIntent pi=PendingIntent.getService(this,2,intent,PendingIntent.FLAG_MUTABLE|PendingIntent.FLAG_CANCEL_CURRENT);
            RemoteInput ri=new RemoteInput.Builder(PIN).setLabel("6 位配对码").setAllowFreeFormInput(true).build();
            b.addAction(new Notification.Action.Builder(null,"输入配对码",pi).addRemoteInput(ri)
                .setAuthenticationRequired(true).setSemanticAction(Notification.Action.SEMANTIC_ACTION_REPLY).build());
        }
        if(ongoing&&!working)b.addAction(new Notification.Action.Builder(null,"取消",PendingIntent.getService(this,3,
            new Intent(this,PairService.class).setAction("cancel"),PendingIntent.FLAG_IMMUTABLE)).build());
        return b.build();
    }
    private void show(String title,String text,boolean input){
        nm.notify(ID,build(title,text,input,true));
    }
    private void finish(String title,String text){
        h.removeCallbacksAndMessages(null);
        if(discovery!=null)discovery.close();
        stopForeground(STOP_FOREGROUND_REMOVE);
        nm.notify(ID+1,build(title,text,false,false));stopSelf();
    }
    private void waitForCode(int next){
        if(working||next==port)return;
        port=next;session=java.util.UUID.randomUUID().toString();
        if(port>0){
            LocalInput.state="已找到本机配对服务";
            show("输入无线调试配对码","保持系统配对窗口打开，点下方输入 6 位数字。",true);
        }else{
            LocalInput.state="正在等待配对窗口";
            show("等待本机配对窗口","打开无线调试，点「使用配对码配对设备」。",false);
        }
    }
    private final Runnable monitor=new Runnable(){
        public void run(){
            if(LocalInput.busy){h.postDelayed(this,350);return;}
            boolean ok=LocalInput.ready();
            if(ok&&MapperService.current!=null&&!MapperService.current.active())MapperService.current.start();
            finish(ok?"本机配对完成":"配对或启动未完成",ok&&MapperService.current!=null&&MapperService.current.active()?"映射已启动，可以关闭无线调试。":LocalInput.state+"。点此返回应用。");
        }
    };
    public int onStartCommand(Intent intent,int flags,int id){
        String action=intent==null?null:intent.getAction();
        if("cancel".equals(action)){stopSelf();return START_NOT_STICKY;}
        if(REPLY.equals(action)){
            if(discovery==null){stopSelf();return START_NOT_STICKY;}
            if(working||port<=0||session==null||!session.equals(intent.getStringExtra("session")))return START_NOT_STICKY;
            Bundle results=RemoteInput.getResultsFromIntent(intent);
            String pin=results==null?"":results.getCharSequence(PIN,"").toString().trim();
            if(!pin.matches("[0-9]{6}")){show("请重新输入","只输入系统显示的 6 位数字。",true);return START_NOT_STICKY;}
            working=true;discovery.close();show("正在配对并启动映射","请稍候，配对码不会保存。",false);
            LocalInput.activate(this,port,pin,0,false);
            h.postDelayed(monitor,300);return START_NOT_STICKY;
        }
        if(discovery!=null)return START_NOT_STICKY;
        nm.cancel(ID+1);
        startForeground(ID,build("等待无线调试配对","点「使用配对码配对设备」，再下拉通知栏。",false,true));
        LocalInput.state="等待本机配对窗口";
        discovery=new Discovery(this,true,this::waitForCode);
        try{discovery.start();}catch(Exception e){finish("无法查找配对服务","检查无线调试和 Wi-Fi 后重试。");return START_NOT_STICKY;}
        h.postDelayed(()->{if(!working)LocalInput.state="配对超时";finish("配对等待已结束","需要时请回到应用重新发起。");},145000);
        return START_NOT_STICKY;
    }
    public void onDestroy(){
        h.removeCallbacksAndMessages(null);
        if(discovery!=null)discovery.close();
        if(!working&&LocalInput.state.startsWith("等待"))LocalInput.state="未激活";
        super.onDestroy();
    }
}
