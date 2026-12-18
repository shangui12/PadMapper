package com.bochun.padmapper;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.*;
import android.provider.Settings;
import android.widget.*;
import android.view.View;
import android.widget.LinearLayout.LayoutParams;

public final class MapperActivity extends Activity {
    private final Handler handler=new Handler();
    private TextView report;
    private Button start, diagnose;
    private final Runnable update=new Runnable(){
        @Override public void run(){
            MapperService s=MapperService.current;
            String r=s==null?"无障碍输入服务未开启":s.status+"\n收到按键 "+s.keyCount+" / 摇杆事件 "+s.motionCount;
            String pairing=getSharedPreferences("local",0).getBoolean("paired",false)?"已配对 · ":"";
            report.setText(pairing+LocalInput.state+"\n"+r);
            start.setEnabled(!LocalInput.busy&&(s==null||!s.starting()));
            activate.setEnabled(!LocalInput.busy&&!LocalInput.ready());
            forget.setEnabled(!LocalInput.busy&&LocalInput.ready());
            diagnose.setText(MapperService.DIAG.enabled?"停止记录":"开始诊断记录");
            start.setText(s!=null&&s.active()?"停止映射":"启动映射");
            handler.postDelayed(this,250);
        }
    };

    private Button activate,forget;
    private LinearLayout box;
    private TextView label(String text,int size){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(0xff20354b);
        t.setLineSpacing(3,1.12f);t.setPadding(0,12,0,10);box.addView(t);return t;
    }
    private Button button(String text, View.OnClickListener action){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);
        b.setOnClickListener(action);box.addView(b);return b;
    }
    @Override public void onCreate(Bundle b){
        super.onCreate(b);
        ScrollView sv=new ScrollView(this);box=new LinearLayout(this);box.setOrientation(1);
        int p=(int)(22*getResources().getDisplayMetrics().density);
        box.setPadding(p,p,p,p);sv.addView(box);setContentView(sv);
        String version="";
        try{version=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(PackageManager.NameNotFoundException ignored){}
        label("平板手柄键鼠   "+version,25).setTypeface(null,1);
        report=label("",16);
        start=button("启动映射",v->toggle());
        start.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff11685d));
        start.setTextColor(0xffffffff);
        Button accessibility=new Button(this);accessibility.setText("开启无障碍输入服务");box.addView(accessibility);
        accessibility.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        label("无线配对",20).setTypeface(null,1);
        label("首次使用请点下方按钮并允许通知。在开发者选项中打开无线调试，点「使用配对码配对设备」。保持弹窗打开，下拉通知栏，展开「平板手柄键鼠」，点「输入配对码」并提交 6 位数字。",15);
        activate=button("开始通知栏配对",v->beginPair());
        button("打开开发者选项",v->settings());
        forget=button("断开键鼠服务",v->{if(MapperService.current!=null)MapperService.current.stop("已停止");LocalInput.drop();});
        label("映射时请保持无线调试开启。停止映射会释放键鼠。平板重启后需重新开启无线调试；已有配对时不用重新填配对码。只连接本机，不读取屏幕。",14);
        label("手柄操作",20).setTypeface(null,1);
        label("左摇杆上下渐进滚动，左右 J / K。右摇杆移动光标，RT 或 R3 左击，LT 右击。\n方向键上、左、右、下对应 1、2、3、4。LB / X 发 Q，RB / Y 发 E。以上各键 8 秒内再按发空格。\nA 空格，B 系统返回，SELECT + START 停止映射。",15);
        label("诊断",20).setTypeface(null,1);
        TextView help=new TextView(this);
        help.setText("诊断默认关闭。开启后，去桌面试左右扳机、按住右扳机推右摇杆，再回来停止并复制。仅内存保存，退出系统进程后清空，不会自动上传。");
        box.addView(help);
        diagnose=new Button(this);box.addView(diagnose);
        diagnose.setOnClickListener(v->{
            if(MapperService.DIAG.enabled){MapperService.DIAG.end(SystemClock.uptimeMillis());toast("已停止，可以复制日志");}
            else if(MapperService.current!=null){MapperService.current.beginDiagnostics();toast("正在记录，可以切到桌面测试");}
            else toast("请先开启无障碍输入服务");
        });
        Button view=new Button(this);view.setText("查看 / 复制诊断日志");box.addView(view);
        view.setOnClickListener(v->showDiagnostics());
    }
    private void settings(){
        try{startActivity(new Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS));}
        catch(Exception e){toast("请手动打开开发者选项");}
    }
    private void beginPair(){
        if(checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED){
            requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},70);return;
        }
        android.app.NotificationManager nm=getSystemService(android.app.NotificationManager.class);
        android.app.NotificationChannel channel=nm.getNotificationChannel(PairService.CHANNEL);
        if(!nm.areNotificationsEnabled()||(channel!=null&&channel.getImportance()==0)){noticeSettings();return;}
        startForegroundService(new Intent(this,PairService.class));settings();
    }
    private void noticeSettings(){
        toast("请允许配对通知，再点开始通知栏配对");
        startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()));
    }
    @Override public void onRequestPermissionsResult(int id,String[] names,int[] grants){
        super.onRequestPermissionsResult(id,names,grants);
        if(id==70){if(grants.length>0&&grants[0]==PackageManager.PERMISSION_GRANTED)beginPair();else toast("通知栏输入需要允许本应用发送通知");}
    }
    private void showDiagnostics(){
        String log=MapperService.DIAG.snapshot();
        ScrollView sv=new ScrollView(this);TextView t=new TextView(this);
        t.setText(log);t.setTextIsSelectable(true);sv.addView(t);
        new android.app.AlertDialog.Builder(this).setTitle("诊断日志").setView(sv)
            .setNegativeButton("关闭",null).setPositiveButton("复制",(d,w)->{
                android.content.ClipboardManager cb=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);
                cb.setPrimaryClip(android.content.ClipData.newPlainText("PadMapper 诊断",log));toast("已复制");
            }).show();
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    private void toggle(){
        MapperService s=MapperService.current;
        if(s==null){toast("请先开启「平板手柄输入」");return;}
        if(s.active()){s.stop("已停止");return;}
        if(LocalInput.ready())s.start();else if(!getSharedPreferences("local",0).getBoolean("paired",false))beginPair();else LocalInput.activate(this,0,"",0,true);
    }
    @Override protected void onResume(){super.onResume();handler.post(update);}
    @Override protected void onPause(){handler.removeCallbacks(update);super.onPause();}
}
