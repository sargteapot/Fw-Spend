package nz.co.fordwalls.fwspend;

import android.app.AlertDialog;
import android.content.Intent;
import android.content.pm.*;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.spec.X509EncodedKeySpec;
import java.util.*;
import javax.net.ssl.HttpsURLConnection;
import org.json.*;

final class SpendUpdater {
    static final int PERMISSION=204;
    static final String PKG="nz.co.fordwalls.fwspend", PIN="c094cc070cd8222a63366e04a79a9ab441224213f7f82cf0b6a6451639276a27";
    static final String ROOT="https://github.com/sargteapot/Fw-Spend/releases/download/";
    static final String FEED="https://raw.githubusercontent.com/sargteapot/Fw-hubapp/catalogue-live/catalogue-signed.json";
    static final String KEY="MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAElGXAv3iG5tKKVOFUpbgmPEv4LTuiNlHAHAfMwTsBdOHB9Z8yM9EjHmYf58s7z552zPCFFp1SiKxkwMIUPu9stw==";
    static final long MAX=100L*1024*1024;
    final MainActivity a;
    final java.util.concurrent.atomic.AtomicBoolean busy=new java.util.concurrent.atomic.AtomicBoolean();
    File pending; Release pendingRelease;
    SpendUpdater(MainActivity a){this.a=a;}
    static class Release{
        final long code,size;final String version,url,hash;
        Release(JSONObject j)throws Exception{
            code=j.getLong("versionCode");size=j.getLong("sizeBytes");version=j.getString("versionName");url=j.getString("apkUrl");hash=j.getString("sha256");
            if(code<1||code>Integer.MAX_VALUE||size<1||size>MAX||!version.matches("[0-9]+(?:\\.[0-9]+){1,3}(?:-alpha)?")||!url.equals(ROOT+"v"+version+"/FW-Spend-"+code+".apk")||!hash.matches("[a-f0-9]{64}")||!PIN.equals(j.getString("certificateSha256")))throw new SecurityException("Invalid release identity");
        }
    }
    static int flags(){return Build.VERSION.SDK_INT>=28?PackageManager.GET_SIGNING_CERTIFICATES:PackageManager.GET_SIGNATURES;}
    static long code(PackageInfo p){return Build.VERSION.SDK_INT>=28?p.getLongVersionCode():p.versionCode;}
    static String hex(byte[] data){StringBuilder s=new StringBuilder();for(byte b:data)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
    static String cert(PackageInfo p)throws Exception{
        android.content.pm.Signature[] sig=Build.VERSION.SDK_INT>=28?(p.signingInfo==null?null:p.signingInfo.getApkContentsSigners()):p.signatures;
        if(sig==null||sig.length!=1)throw new SecurityException("Invalid signer");
        return hex(MessageDigest.getInstance("SHA-256").digest(sig[0].toByteArray()));
    }
    PackageInfo installed()throws Exception{
        PackageInfo p=a.getPackageManager().getPackageInfo(PKG,flags());
        if(!PIN.equals(cert(p)))throw new SecurityException("Installed app is not the permanent signed release");
        return p;
    }
    static boolean allowed(URL u,boolean feed){
        String h=u.getHost().toLowerCase(Locale.ROOT);
        return "https".equals(u.getProtocol())&&u.getUserInfo()==null&&u.getRef()==null&&(u.getPort()==-1||u.getPort()==443)
          &&(feed?h.equals("raw.githubusercontent.com"):Arrays.asList("github.com","release-assets.githubusercontent.com","objects.githubusercontent.com","github-releases.githubusercontent.com").contains(h));
    }
    static HttpsURLConnection connect(String raw,boolean feed)throws Exception{
        URL u=new URL(raw);
        for(int i=0;i<5;i++){
            if(!allowed(u,feed))throw new SecurityException("Untrusted update URL");
            HttpsURLConnection c=(HttpsURLConnection)u.openConnection();c.setInstanceFollowRedirects(false);c.setUseCaches(false);c.setRequestProperty("Cache-Control","no-cache");c.setRequestProperty("User-Agent","FW-Spend");c.setConnectTimeout(15000);c.setReadTimeout(30000);
            int status=c.getResponseCode();if(status==200)return c;
            String next=c.getHeaderField("Location");c.disconnect();
            if(!feed&&(status==301||status==302||status==303||status==307||status==308)&&next!=null){u=new URL(u,next);continue;}
            throw new IOException("Update service HTTP "+status);
        }
        throw new IOException("Too many redirects");
    }
    static byte[] read(InputStream in,int max)throws Exception{try(InputStream src=in;ByteArrayOutputStream out=new ByteArrayOutputStream()){byte[] buf=new byte[8192];int n;while((n=src.read(buf))!=-1){if(out.size()+n>max)throw new IOException("Metadata too large");out.write(buf,0,n);}return out.toByteArray();}}
    Release latest()throws Exception{
        long current=code(installed());HttpsURLConnection c=connect(FEED,true);JSONObject env;
        try{env=new JSONObject(new String(read(c.getInputStream(),1024*1024),StandardCharsets.UTF_8));}finally{c.disconnect();}
        byte[] payload=Base64.getDecoder().decode(env.getString("payload"));java.security.Signature sig=java.security.Signature.getInstance("SHA256withECDSA");sig.initVerify(KeyFactory.getInstance("EC").generatePublic(new X509EncodedKeySpec(Base64.getDecoder().decode(KEY))));sig.update(payload);
        if(!sig.verify(Base64.getDecoder().decode(env.getString("signature"))))throw new SecurityException("Catalogue signature invalid");
        JSONObject feed=new JSONObject(new String(payload,StandardCharsets.UTF_8));long seq=feed.getLong("sequence"),end=feed.getLong("expiresAt"),now=System.currentTimeMillis()/1000;
        if(feed.getInt("schema")!=1||seq<=0||seq>now+600||end<=now||end<=seq||end-seq>7*86400L||seq<a.prefs.getLong("updateFeedSequence",0))throw new SecurityException("Catalogue expired or older than last check");
        JSONArray apps=feed.getJSONArray("apps");Release best=null;boolean found=false;
        for(int i=0;i<apps.length();i++){JSONObject app=apps.getJSONObject(i);if(!PKG.equals(app.optString("packageName")))continue;
            if(found||!"spend".equals(app.optString("id"))||!Arrays.asList("experimental","public").contains(app.optString("status")))throw new SecurityException("App not authorised");found=true;
            JSONArray rs=app.getJSONArray("releases");for(int j=0;j<rs.length();j++){JSONObject row=rs.getJSONObject(j);Release r=new Release(row);if(row.optInt("minSdk",26)<=Build.VERSION.SDK_INT&&r.code>current&&(best==null||r.code>best.code))best=r;}
        }
        if(!found)throw new IOException("Spend not listed in current catalogue");
        a.prefs.edit().putLong("updateFeedSequence",seq).apply();return best;
    }
    void ui(Runnable r){a.runOnUiThread(()->{if(!a.isFinishing()&&!a.isDestroyed())r.run();});}
    void message(String s){ui(()->Toast.makeText(a,s,Toast.LENGTH_LONG).show());}
    void check(){
        if(!busy.compareAndSet(false,true)){message("Update check already running");return;}message("Checking signed FW catalogue…");
        new Thread(()->{try{Release r=latest();if(r==null)message("FW Spend is up to date in the published catalogue");else ui(()->new AlertDialog.Builder(a).setTitle("FW Spend update").setMessage("Available: "+r.version+"\nDownload and verify the signed update? Keep a current backup before updating.").setNegativeButton("Later",null).setPositiveButton("Download",(d,w)->download(r)).show());}
        catch(Exception e){message("Update check failed: "+e.getMessage());}finally{busy.set(false);}},"spend-check").start();
    }
    void verify(File f,Release r)throws Exception{
        if(f.length()!=r.size)throw new SecurityException("APK size mismatch");MessageDigest md=MessageDigest.getInstance("SHA-256");
        try(InputStream in=new FileInputStream(f)){byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)md.update(buf,0,n);}
        if(!r.hash.equals(hex(md.digest())))throw new SecurityException("APK checksum mismatch");
        PackageInfo old=installed(),next=a.getPackageManager().getPackageArchiveInfo(f.getAbsolutePath(),flags());
        if(next==null||!PKG.equals(next.packageName)||code(next)!=r.code||code(next)<=code(old)||!r.version.equals(next.versionName)||!PIN.equals(cert(next))||next.applicationInfo==null||next.applicationInfo.minSdkVersion>Build.VERSION.SDK_INT||(next.applicationInfo.flags&ApplicationInfo.FLAG_DEBUGGABLE)!=0)throw new SecurityException("APK identity rejected");
    }
    void download(Release r){
        if(!busy.compareAndSet(false,true)){message("Updater busy");return;}message("Downloading and verifying…");
        new Thread(()->{File f=null;try{
            File dir=new File(a.getCacheDir(),"updates");if(!dir.isDirectory()&&!dir.mkdirs())throw new IOException("Cache unavailable");
            f=File.createTempFile("FW-Spend-", ".apk",dir);HttpsURLConnection conn=connect(r.url,false);
            try(InputStream in=conn.getInputStream();FileOutputStream out=new FileOutputStream(f)){byte[] buf=new byte[65536];int n;long count=0;while((n=in.read(buf))!=-1){count+=n;if(count>r.size)throw new IOException("Download exceeds expected size");out.write(buf,0,n);}out.getFD().sync();}finally{conn.disconnect();}
            verify(f,r);File ready=f;if(a.isDestroyed()||a.isFinishing()){ready.delete();return;}
            ui(()->{if(pending!=null)pending.delete();pending=ready;pendingRelease=r;offerInstall();});
        }catch(Exception e){if(f!=null)f.delete();message("Update rejected: "+e.getMessage());}finally{busy.set(false);}},"spend-download").start();
    }
    void offerInstall(){new AlertDialog.Builder(a).setTitle("Verified update ready").setMessage("Package, newer version, checksum and permanent signer match. Android will ask you to confirm installation.").setNegativeButton("Later",null).setPositiveButton("Install",(d,w)->install()).show();}
    void install(){
        if(pending==null||pendingRelease==null){message("Download the update again");return;}
        if(!a.getPackageManager().canRequestPackageInstalls()){
            new AlertDialog.Builder(a).setTitle("Android installation permission").setMessage("Android requires permission to install from FW Spend. You can instead update using FW Hub.").setNegativeButton("Cancel",null).setPositiveButton("Open settings",(d,w)->{try{a.startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,Uri.parse("package:"+PKG)),PERMISSION);}catch(Exception e){message("Could not open installation settings");}}).show();return;
        }
        if(!busy.compareAndSet(false,true)){message("Updater busy");return;}
        final File f=pending;final Release r=pendingRelease;new Thread(()->{try{verify(f,r);ui(()->{try{Uri uri=FileProvider.getUriForFile(a,PKG+".updates",f);a.startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"application/vnd.android.package-archive").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){message("Could not open Android installer");}});}catch(Exception e){message("Update rejected: "+e.getMessage());}finally{busy.set(false);}},"spend-install").start();
    }
    void permissionResult(){if(pending!=null&&a.getPackageManager().canRequestPackageInstalls())offerInstall();}
}
