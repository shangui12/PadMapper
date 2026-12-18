package com.bochun.padmapper;
import java.net.*;
import java.io.*;
import com.zyz4.gkme.controlled.RemoteGamepadDevice;
public final class InputBridge {
    static final int HELLO=0x504d0901, OPEN=1, CLOSE=2, REPORT=3;
    private int kb=-1,mouse=-1;
    private void release(){
        if(kb>=0)RemoteGamepadDevice.nativeDestroyInput(kb);
        if(mouse>=0)RemoteGamepadDevice.nativeDestroyInput(mouse);
        kb=mouse=-1;
    }
    private int request(int op,DataInputStream in)throws IOException{
        if(op==CLOSE){release();return 0;}
        if(op==OPEN){
            release();
            kb=RemoteGamepadDevice.nativeCreateKeyboard();
            mouse=RemoteGamepadDevice.nativeCreateMouse();
            if(kb<0||mouse<0){release();return -1;}
            return 0;
        }
        if(op!=REPORT||kb<0||mouse<0)throw new IOException();
        int x=in.readShort(),y=in.readShort(),w=in.readShort(),b=in.readUnsignedByte(),n=in.readByte();
        if(Math.abs(x)>512||Math.abs(y)>512||Math.abs(w)>240||b>3||n< -1||n>12)throw new IOException();
        int k=0;
        if(n>=0){
            int[] keys=new int[n];
            for(int i=0;i<n;i++){
                int v=in.readUnsignedByte();
                if(v!=0x14&&v!=8&&v!=13&&v!=14&&v!=44&&(v<30||v>33))throw new IOException();
                keys[i]=v;
            }
            k=RemoteGamepadDevice.nativeWriteKeyboard(kb,0,keys);
        }
        int m=RemoteGamepadDevice.nativeWriteMouse(mouse,x,y,w,0,b);
        return k!=0?k:m;
    }
    private void run(int port,byte[] key)throws Exception{
        try(Socket s=new Socket("127.0.0.1",port)){
            Handshake.verify(s,key,false);
            s.setSoTimeout(0);
            DataInputStream in=new DataInputStream(new BufferedInputStream(s.getInputStream()));
            DataOutputStream out=new DataOutputStream(s.getOutputStream());
            if(!RemoteGamepadDevice.isLoaded())throw new IOException(RemoteGamepadDevice.loadError());
            out.writeInt(HELLO);
            for(int op;(op=in.read())!=-1;)out.writeInt(request(op,in));
        }finally{release();}
    }
    public static void main(String[] args)throws Exception{
        if(android.os.Process.myUid()!=2000||args.length!=1)return;
        if(args[0].equals("--check")){
            byte[] key=Handshake.random();
            try(ServerSocket l=Handshake.listener()){
                l.setSoTimeout(5000);
                new Thread(()->{try{new InputBridge().run(l.getLocalPort(),key);}catch(Exception e){e.printStackTrace();}}).start();
                try(Socket c=l.accept()){
                    Handshake.verify(c,key,true);
                    DataInputStream in=new DataInputStream(c.getInputStream());
                    if(in.readInt()!=HELLO)throw new IOException();
                    for(byte[] data:new byte[][]{{OPEN},{REPORT,0,0,0,0,0,0,0,0},{CLOSE}}){
                        c.getOutputStream().write(data);
                        if(in.readInt()!=0)throw new IOException();
                    }
                    System.out.println("PadMapper loopback and keyboard/mouse OK");
                }
            }
            return;
        }
        String line=new BufferedReader(new InputStreamReader(System.in)).readLine();
        if(line==null||line.length()!=44)return;
        new InputBridge().run(Integer.parseInt(args[0]),java.util.Base64.getDecoder().decode(line));
    }
}
