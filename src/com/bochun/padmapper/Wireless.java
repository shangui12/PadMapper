package com.bochun.padmapper;
import android.content.*;
import android.security.keystore.*;
import java.io.*;
import java.security.*;
import java.security.cert.X509Certificate;
import java.util.Date;
import java.util.concurrent.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import javax.security.auth.x500.X500Principal;
import org.bouncycastle.x509.X509V3CertificateGenerator;
import io.github.muntashirakon.adb.*;
import io.github.muntashirakon.adb.android.AdbMdns;

final class Wireless extends AbsAdbConnectionManager {
    static final String HOST="127.0.0.1", ALIAS="PadMapper.Local.v1";
    private final PrivateKey key;
    private final X509Certificate cert;
    protected PrivateKey getPrivateKey(){return key;}
    protected X509Certificate getCertificate(){return cert;}
    protected String getDeviceName(){return "PadMapper";}
    Wireless(Context c)throws Exception{
        setApi(android.os.Build.VERSION.SDK_INT);
        setTimeout(6,TimeUnit.SECONDS);
        setThrowOnUnauthorised(true);
        KeyStore ks=KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        SecretKey aes=(SecretKey)ks.getKey(ALIAS,null);
        if(aes==null){
            KeyGenerator kg=KeyGenerator.getInstance("AES","AndroidKeyStore");
            kg.init(new KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT|KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes("GCM").setEncryptionPaddings("NoPadding").setKeySize(256).build());
            aes=kg.generateKey();
        }
        File file=new File(c.getNoBackupFilesDir(),"local.identity");
        Cipher box=Cipher.getInstance("AES/GCM/NoPadding");
        if(file.exists()){
            byte[] blob=java.nio.file.Files.readAllBytes(file.toPath());
            box.init(Cipher.DECRYPT_MODE,aes,new GCMParameterSpec(128,blob,0,12));
            byte[] plain=box.doFinal(blob,12,blob.length-12);
            DataInputStream in=new DataInputStream(new ByteArrayInputStream(plain));
            byte[] pk=new byte[in.readInt()];in.readFully(pk);
            key=KeyFactory.getInstance("RSA").generatePrivate(new java.security.spec.PKCS8EncodedKeySpec(pk));
            cert=(X509Certificate)java.security.cert.CertificateFactory.getInstance("X.509").generateCertificate(in);
            java.util.Arrays.fill(pk,(byte)0);java.util.Arrays.fill(plain,(byte)0);
        }else{
            KeyPairGenerator gen=KeyPairGenerator.getInstance("RSA");gen.initialize(2048);
            java.security.KeyPair kp=gen.generateKeyPair();key=kp.getPrivate();
            X509V3CertificateGenerator g=new X509V3CertificateGenerator();
            X500Principal principal=new X500Principal("CN=PadMapper");
            g.setIssuerDN(principal);g.setSubjectDN(principal);
            g.setSerialNumber(java.math.BigInteger.valueOf(System.currentTimeMillis()));
            g.setNotBefore(new Date(System.currentTimeMillis()-86400000L));
            g.setNotAfter(new Date(System.currentTimeMillis()+315360000000L));
            g.setPublicKey(kp.getPublic());g.setSignatureAlgorithm("SHA256withRSA");
            cert=g.generate(key);
            ByteArrayOutputStream bytes=new ByteArrayOutputStream();
            DataOutputStream data=new DataOutputStream(bytes);
            byte[] raw=key.getEncoded();data.writeInt(raw.length);data.write(raw);data.write(cert.getEncoded());
            box.init(Cipher.ENCRYPT_MODE,aes);
            File tmp=new File(c.getNoBackupFilesDir(),"local.tmp");
            try(FileOutputStream out=new FileOutputStream(tmp)){
                out.write(box.getIV());out.write(box.doFinal(bytes.toByteArray()));
            }
            if(!tmp.renameTo(file))throw new IOException();
        }
    }
    void enroll(Context c,int port,String pin)throws Exception{
        if(port<=1023)throw new IOException("pairing");
        if(!pair(HOST,port,pin))throw new IOException();
    }
    private volatile AdbStream bridgeStream;
    void launch(Context c,int port,int listener,byte[] key)throws Exception{
        if(port==0)port=Discovery.connection(c);
        if(!connect(HOST,port))throw new IOException();
        String apk=c.getApplicationInfo().sourceDir,lib=c.getApplicationInfo().nativeLibraryDir;
        if(!apk.matches("/[a-zA-Z0-9_./~=+\\-]+")||!lib.matches("/[a-zA-Z0-9_./~=+\\-]+"))throw new IOException();
        String cmd="exec env CLASSPATH='"+apk+"' /system/bin/app_process -Djava.library.path='"+lib+"' /system/bin --nice-name=padmapper-input com.bochun.padmapper.InputBridge "+listener;
        android.util.Log.i("PadMapperStage","WIRELESS_CONNECTED");
        AdbStream stream=openStream("exec:"+cmd);
        bridgeStream=stream;
        byte[] line=(java.util.Base64.getEncoder().encodeToString(key)+"\n").getBytes("US-ASCII");
        try { stream.write(line,0,line.length); } finally { java.util.Arrays.fill(line,(byte)0); }
        android.util.Log.i("PadMapperStage","BRIDGE_START_SENT");
    }
}
