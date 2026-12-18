package com.bochun.padmapper;
import java.net.*;
import java.io.*;
import java.security.*;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
final class Handshake {
    static byte[] random(){byte[] b=new byte[32];new SecureRandom().nextBytes(b);return b;}
    static byte[] sign(byte[] key,byte role,byte[] a,byte[] b)throws Exception{
        Mac m=Mac.getInstance("HmacSHA256");
        m.init(new SecretKeySpec(key,"HmacSHA256"));
        m.update(role);m.update(a);return m.doFinal(b);
    }
    static void verify(Socket s,byte[] key,boolean server)throws Exception{
        s.setSoTimeout(1500);s.setTcpNoDelay(true);
        DataInputStream in=new DataInputStream(s.getInputStream());
        OutputStream out=s.getOutputStream();
        byte[] a=random(),b=random(),check=new byte[32];
        if(server){
            out.write(a);in.readFully(b);in.readFully(check);
            if(!MessageDigest.isEqual(check,sign(key,(byte)1,a,b)))throw new SecurityException();
            out.write(sign(key,(byte)2,a,b));
        }else{
            in.readFully(a);out.write(b);out.write(sign(key,(byte)1,a,b));in.readFully(check);
            if(!MessageDigest.isEqual(check,sign(key,(byte)2,a,b)))throw new SecurityException();
        }
    }
    static ServerSocket listener() throws IOException{
        return new ServerSocket(0,4,InetAddress.getByName("127.0.0.1"));
    }
}
