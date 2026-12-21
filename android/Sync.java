package kr.ax.radio;
import android.app.*;
import android.app.job.*;
import android.content.*;
import android.net.Uri;
import android.provider.MediaStore;
import android.security.keystore.*;
import android.util.Base64;
import java.io.*;
import java.net.*;
import java.security.*;
import javax.crypto.*;
import javax.crypto.spec.GCMParameterSpec;
import java.time.*;
import org.json.*;

public class Sync extends JobService {
 static final String ROOT="https://api.github.com/repos/skykelly/ax-daily-briefing/releases/";
 static SharedPreferences prefs(Context c){return c.getSharedPreferences("ax",0);}
 static String today(){return LocalDate.now(ZoneId.of("Asia/Seoul")).toString();}
 static synchronized String vault(Context c,String token)throws Exception{
  KeyStore ks=KeyStore.getInstance("AndroidKeyStore"); ks.load(null);
  if(!ks.containsAlias("ax")){
   KeyGenerator g=KeyGenerator.getInstance("AES","AndroidKeyStore");
   g.init(new KeyGenParameterSpec.Builder("ax",3).setBlockModes("GCM").setEncryptionPaddings("NoPadding").build());g.generateKey();
  }
  Key key=ks.getKey("ax",null);
  Cipher cipher=Cipher.getInstance("AES/GCM/NoPadding");
  if(token!=null){
   cipher.init(Cipher.ENCRYPT_MODE,key);
   String data=Base64.encodeToString(cipher.getIV(),2)+"."+Base64.encodeToString(cipher.doFinal(token.getBytes("UTF-8")),2);
   prefs(c).edit().putString("auth",data).apply();return token;
  }
  String[] parts=prefs(c).getString("auth","").split("[.]");
  cipher.init(Cipher.DECRYPT_MODE,key,new GCMParameterSpec(128,Base64.decode(parts[0],2)));
  return new String(cipher.doFinal(Base64.decode(parts[1],2)),"UTF-8");
 }
 static class Missing extends IOException {}
 static InputStream open(String path,String token,boolean binary)throws Exception{
  URL url=new URL(ROOT+path);
  for(int i=0;i<4;i++){
   HttpURLConnection h=(HttpURLConnection)url.openConnection();
   h.setInstanceFollowRedirects(false); h.setConnectTimeout(15000);h.setReadTimeout(30000);
   h.setRequestProperty("User-Agent","AX-Galaxy");
   if(i==0) h.setRequestProperty("Authorization","Bearer "+token);
   h.setRequestProperty("Accept",binary?"application/octet-stream":"application/vnd.github+json");
   int code=h.getResponseCode();
   if(code==200)return h.getInputStream();
   String location=h.getHeaderField("Location");h.disconnect();
   if(code==404)throw new Missing();
   if(code==401||code==403)throw new SecurityException();
   if(code/100!=3||location==null)throw new IOException();
   url=new URL(location);
   if(!url.getProtocol().equals("https")||!url.getHost().endsWith(".githubusercontent.com"))throw new IOException();
  }
  throw new IOException();
 }
 static synchronized String download(Context c,String day){
  try{
   String token=vault(c,null);
   StringBuilder json=new StringBuilder();
   try(BufferedReader r=new BufferedReader(new InputStreamReader(open("tags/audio-"+day,token,false),"UTF-8"))){
    String line; while((line=r.readLine())!=null)json.append(line);
   }
   catch(Missing e){
    try(InputStream probe=open("?per_page=1",token,false)){
     return day.equals("sample")?"샘플이 없습니다.":day+" 브리핑 게시 전 · 저장소 연결 정상";
    }catch(Missing hidden){
     return "토큰의 skykelly/ax-daily-briefing 선택과 Contents 읽기 권한을 확인하세요.";
    }
   }
   JSONArray assets=new JSONObject(json.toString()).getJSONArray("assets");
   String name="AX-"+day+".mp3";
   for(int i=0;i<assets.length();i++){
    JSONObject a=assets.getJSONObject(i);
    if(!name.equals(a.getString("name"))||!"uploaded".equals(a.optString("state")))continue;
    long id=a.getLong("id"),size=a.getLong("size");
    if(size<=0||size>100000000)throw new IOException();
    ContentResolver cr=c.getContentResolver();
    String old=prefs(c).getString(day,"");
    if(old.startsWith(id+" ")){
     try(InputStream check=cr.openInputStream(Uri.parse(old.substring(old.indexOf(' ')+1)))){
      if(check!=null)return name+" · 이미 저장됨";
     }catch(FileNotFoundException ignored){}
    }
    ContentValues v=new ContentValues();
    v.put("_display_name",name);v.put("mime_type","audio/mpeg");v.put("relative_path","Download/AX");v.put("is_pending",1);
    Uri uri=cr.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,v);
    if(uri==null)throw new IOException();
    try{
     MessageDigest hash=MessageDigest.getInstance("SHA-256");
     try(InputStream in=open("assets/"+id,token,true);OutputStream out=cr.openOutputStream(uri)){
      byte[] b=new byte[32768];long count=0;int n;
      while((n=in.read(b))!=-1){
       count+=n;if(count>size)throw new IOException();
       hash.update(b,0,n);out.write(b,0,n);
      }
      if(count!=size)throw new IOException();
     }
     StringBuilder sha=new StringBuilder("sha256:");
     for(byte x:hash.digest())sha.append(String.format("%02x",x));
     if(a.optString("digest").startsWith("sha256:")&&!sha.toString().equals(a.getString("digest")))throw new IOException();
     v.clear();v.put("is_pending",0);if(cr.update(uri,v,null,null)!=1)throw new IOException();
    }catch(Exception e){cr.delete(uri,null,null);throw e;}
    prefs(c).edit().putString(day,id+" "+uri).putString("last",uri.toString()).apply();
    try{
     NotificationManager nm=c.getSystemService(NotificationManager.class);
     nm.createNotificationChannel(new NotificationChannel("audio","새 브리핑",3));
     Intent play=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,"audio/mpeg").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
     nm.notify(1,new Notification.Builder(c,"audio").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("AX 브리핑 듣기").setContentText(name).setAutoCancel(true).setContentIntent(PendingIntent.getActivity(c,0,play,PendingIntent.FLAG_IMMUTABLE)).build());
    }catch(Exception ignored){}
    return name+" 저장 완료";
   }
   return "MP3 게시 대기 중";
  }catch(Missing e){return "MP3 다운로드 주소가 바뀌었습니다. 다시 시도하세요.";}
   catch(FileNotFoundException e){return "다운로드 폴더 저장 실패";}
   catch(SecurityException e){return "토큰 만료 또는 접근 제한 · Contents 읽기 권한 확인";}
   catch(Exception e){return "연결 또는 저장 실패 · "+e.getClass().getSimpleName();}
 }
 public boolean onStartJob(JobParameters p){
  if(!prefs(this).contains("auth"))return false;
  new Thread(()->{
   String result=download(this,today());
   prefs(this).edit().putString("status",today()+" · "+result).apply();
   jobFinished(p,false);
  }).start();return true;
 }
 public boolean onStopJob(JobParameters p){return false;}
}
