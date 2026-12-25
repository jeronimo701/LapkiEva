// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import java.io.*;
import java.net.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;
import java.util.concurrent.CancellationException;
import java.util.function.*;
import java.util.zip.*;

/** Only these exact upstream model bytes; never installs the source APK. */
final class LapkiRnntStore {
 static final String BASE_ID="gigaam-v4-rnnt", DEV_ID="gigaam-dev-it-decoder";
 static final String NORMAL="lapki-rnnt-normal", IT="lapki-rnnt-it";
 static final long APK_SIZE=381050543L;
 static final String APK="https://github.com/amidexe/govorun-lite/releases/download/v2.2.112/Govorun-Android-2.2.112.apk";
 static final String DEV="https://raw.githubusercontent.com/Realmagnum/govorun-lite/169064c82fdb296b634eeef78913e2e2145711a5/android/scripts/gigaam-dev/decoder.onnx";
 static final Uri PROVIDER=Uri.parse("content://ru.nanospora.evabag.models");
 static final String PREF="lapki_rnnt_modes";
 record Part(String name,long bytes,String sha,long start,long transfer,boolean deflate){}
 static final Part ENCODER=new Part("encoder.int8.onnx",242986632L,"1af20471da2556a18af2438b0729c62a020475f72b2f4fce5e01b6fc8f4357c3",100387816L,242986632L,false);
 static final Part TOKENS=new Part("tokens.txt",5961L,"612c6364586d5f263bff74576767e4282729f1bc7ff89d112ac2300cead6f0d9",343374512L,2853L,true);
 static final Part STOCK=new Part("decoder.onnx",6423427L,"e92cd311b5a941d2f2e7cc1864548faa8318dc4d87613c262cedb5094afaad4b",93964316L,6423427L,false);
 static final Part PATCH=new Part("decoder.dev.onnx",6417310L,"646c3bc98d319e1b3df7d04aefe29441c6c108d1b5aa9a5eeeb06a583335a29c",-1L,6417310L,false);
 static List<Part> parts(String id){if(BASE_ID.equals(id))return List.of(ENCODER,TOKENS,STOCK);if(DEV_ID.equals(id))return List.of(PATCH);throw new IllegalArgumentException("Unknown model");}
 static long transfer(String id){return parts(id).stream().mapToLong(Part::transfer).sum();}
 static long installed(String id){return parts(id).stream().mapToLong(Part::bytes).sum();}
 static File dir(Context c,String id){return new File(c.getNoBackupFilesDir(),"lapki-rnnt-v1/"+id);}
 static SharedPreferences prefs(Context c){return c.getSharedPreferences(PREF,Context.MODE_PRIVATE);}
 static boolean normal(Context c){return prefs(c).getBoolean("normal_rnnt",false);}
 static boolean it(Context c){return prefs(c).getBoolean("it_on",false);}
 static void selectNormal(Context c,boolean rnnt){prefs(c).edit().putBoolean("normal_rnnt",rnnt).putBoolean("it_on",false).apply();}
 static void selectIt(Context c,boolean on){prefs(c).edit().putBoolean("it_on",on && normal(c)).apply();}
 static String captureSelection(Context c){return normal(c)?(it(c)?IT:NORMAL):SharedGiga.selected(c);}
 static boolean isRnnt(String mode){return NORMAL.equals(mode)||IT.equals(mode);}
 // Install readiness only: every part is hashed again before opening a new native model.
 static boolean localReady(Context c,String id){if(prefs(c).getBoolean("bad_"+id,false))return false;for(var p:parts(id)){var f=new File(dir(c,id),p.name());if(!f.isFile()||f.length()!=p.bytes())return false;}return true;}
 private static volatile Set<String> sharedIds=Set.of();
 private static volatile long sharedChecked=0;
 static Set<String> refreshShared(Context c,boolean force){
  long now=android.os.SystemClock.elapsedRealtime();
  if(!force&&now-sharedChecked<2500)return sharedIds;
  if(!SharedGiga.providerInstalled(c)){sharedIds=Set.of();sharedChecked=now;return sharedIds;}
  try {
   Bundle response=c.getContentResolver().call(PROVIDER,"list_ready_it_speech_v1",null,null);
   var ids=response==null?null:response.getStringArrayList("ready_ids");
   if(ids==null)sharedIds=Set.of();else{
    var checked=new HashSet<String>();for(String id:ids)if(BASE_ID.equals(id)||DEV_ID.equals(id))checked.add(id);
    sharedIds=Set.copyOf(checked);
   }
  }catch(RuntimeException ignored){sharedIds=Set.of();}
  sharedChecked=now;return sharedIds;
 }
 static boolean available(Context c,String id){return localReady(c,id)||refreshShared(c,false).contains(id);}
 static boolean availableBoth(Context c){return available(c,BASE_ID)&&available(c,DEV_ID);}
 static boolean localAny(Context c){return localReady(c,BASE_ID);}
 private static void cancel(BooleanSupplier stop){if(stop.getAsBoolean())throw new CancellationException();}
 private static boolean hostAllowed(URL u){
  return "https".equalsIgnoreCase(u.getProtocol())&&u.getUserInfo()==null&&(u.getPort()==-1||u.getPort()==443)&&Set.of("github.com","release-assets.githubusercontent.com","objects.githubusercontent.com","raw.githubusercontent.com").contains(u.getHost().toLowerCase(Locale.ROOT));
 }
 private static HttpURLConnection open(Part p,BooleanSupplier stop)throws IOException{
  URL url=URI.create(p.start()<0?DEV:APK).toURL();
  for(int hops=0;hops<6;hops++){
   cancel(stop);if(!hostAllowed(url))throw new IOException("Untrusted model host");
   var c=(HttpURLConnection)url.openConnection();
   try{
    c.setInstanceFollowRedirects(false);c.setConnectTimeout(20000);c.setReadTimeout(30000);
    c.setRequestProperty("Accept-Encoding","identity");
    if(p.start()>=0)c.setRequestProperty("Range","bytes="+p.start()+"-"+(p.start()+p.transfer()-1));
    int status=c.getResponseCode();
    if(status>=300&&status<=399){
     String next=c.getHeaderField("Location");c.disconnect();if(next==null)throw new IOException("Missing redirect");
     url=new URL(url,next);continue;
    }
    if(p.start()>=0){
     String range="bytes "+p.start()+"-"+(p.start()+p.transfer()-1)+"/"+APK_SIZE;
     if(status!=206||!range.equals(c.getHeaderField("Content-Range")))throw new IOException("Exact range unavailable");
    }else if(status!=200)throw new IOException("Decoder unavailable");
    if(c.getContentLengthLong()!=p.transfer())throw new IOException("Unexpected response length");
    String encoding=c.getContentEncoding();if(encoding!=null&&!"identity".equalsIgnoreCase(encoding))throw new IOException("Unexpected encoding");
    return c;
   }catch(IOException|RuntimeException e){c.disconnect();throw e;}
  }
  throw new IOException("Too many redirects");
 }
 static synchronized void download(Context c,String id,BooleanSupplier stop,IntConsumer progress)throws IOException{
  var parts=parts(id);var dest=dir(c,id);var root=dest.getParentFile();
  if(root==null||(!root.isDirectory()&&!root.mkdirs()))throw new IOException("No model storage");
  if(root.getUsableSpace()<installed(id)+32_000_000L)throw new IOException("Not enough storage");
  Path stage=Files.createTempDirectory(root.toPath(),".download-");
  try {
   long done=0,total=transfer(id);
   for(var p:parts){
    cancel(stop);
    final long previous=done;
    var conn=open(p,stop);
    try(var input=new BufferedInputStream(conn.getInputStream())){
     File target=stage.resolve(p.name()).toFile();
     if(p.deflate()){
      byte[] compressed=new byte[(int)p.transfer()];
      new DataInputStream(input).readFully(compressed);
      if(input.read()!=-1)throw new IOException("Invalid compressed tokens");
      Inflater inflater=new Inflater(true);
      try(var expanded=new InflaterInputStream(new ByteArrayInputStream(compressed),inflater)){
       LapkiLocalSpeechStore.copyVerified(expanded,target,p.bytes(),p.sha(),stop,q->{},true);
      }finally{inflater.end();}
      progress.accept((int)((previous+p.transfer())*100/total));
     }else{
      LapkiLocalSpeechStore.copyVerified(input,target,p.bytes(),p.sha(),stop,q->progress.accept((int)((previous+p.transfer()*q/100)*100/total)),true);
     }
    }finally{conn.disconnect();}
    done+=p.transfer();
   }
   cancel(stop);
   // Fresh verified content atomically installed; existing working folder kept until all downloads pass.
   SharedGiga.mutateModels(()->{
   cancel(stop);
   if(dest.exists()){
    Path backup=Files.createTempDirectory(root.toPath(),".old-");
    Files.delete(backup);
    Files.move(dest.toPath(),backup,StandardCopyOption.ATOMIC_MOVE);
    try{Files.move(stage,dest.toPath(),StandardCopyOption.ATOMIC_MOVE);}
    catch(IOException|RuntimeException failure){Files.move(backup,dest.toPath(),StandardCopyOption.ATOMIC_MOVE);throw failure;}
    clean(backup,parts);
   }else Files.move(stage,dest.toPath(),StandardCopyOption.ATOMIC_MOVE);
   prefs(c).edit().remove("bad_"+id).apply();
   });progress.accept(100);
  }finally{clean(stage,parts);}
 }
 static long localBytes(Context c,String id){long n=0;for(var part:parts(id)){File f=new File(dir(c,id),part.name());if(f.isFile())n+=f.length();}return n;}
 static synchronized void delete(Context c,String id)throws IOException{
  SharedGiga.mutateModels(()->{
   clean(dir(c,id).toPath(),parts(id));prefs(c).edit().remove("bad_"+id).apply();
  });
 }
 private static void clean(Path folder,List<Part> parts)throws IOException{
  if(Files.isSymbolicLink(folder))throw new IOException("Invalid model folder");
  for(var part:parts)Files.deleteIfExists(folder.resolve(part.name()));
  // Only our fixed files; unknown files are left in a private folder.
  try{Files.deleteIfExists(folder);}catch(DirectoryNotEmptyException ignored){}
 }
 private static String hex(byte[] data){StringBuilder b=new StringBuilder();for(byte v:data)b.append(String.format(Locale.ROOT,"%02x",v&255));return b.toString();}
 private static void verify(File f,Part p)throws IOException{
  if(!f.isFile()||f.length()!=p.bytes())throw new IOException("Missing model part");
  MessageDigest md;try{md=MessageDigest.getInstance("SHA-256");}catch(NoSuchAlgorithmException e){throw new AssertionError(e);}
  try(var in=new BufferedInputStream(new FileInputStream(f))){byte[] b=new byte[262144];for(int n;(n=in.read(b))>=0;){if(n>0)md.update(b,0,n);}}
  if(!p.sha().equals(hex(md.digest())))throw new IOException("Corrupt model part");
 }
 static final class OpenParts implements Closeable{
  private final Map<String,File> files=new HashMap<>();
  private final List<Path> scratch=new ArrayList<>();
  File file(Part p)throws IOException{File f=files.get(p.name());if(f==null)throw new IOException("Missing model part");return f;}
  boolean add(Context c,String id,List<Part> requested)throws IOException{
   boolean prefer=SharedGiga.useLocalSpeech(c);
   IOException first=null;
   for(boolean local:new boolean[]{prefer,!prefer})try{
    if(local){
     if(!localReady(c,id))throw new IOException("Local model missing");
     try{for(var p:requested){File f=new File(dir(c,id),p.name());verify(f,p);files.put(p.name(),f);}return true;}
     catch(IOException corrupted){prefs(c).edit().putBoolean("bad_"+id,true).apply();throw corrupted;}
    }else{addShared(c,id,requested);return false;}
   }catch(IOException|RuntimeException failure){for(var p:requested)files.remove(p.name());if(first==null)first=failure instanceof IOException io?io:new IOException(failure);}
   throw first==null?new IOException("Model missing"):first;
  }
  private void addShared(Context c,String id,List<Part> requested)throws IOException{
   var full=parts(id);
   // Provider protocol is signature-bound. Check exact pin metadata AND actual bytes.
   Bundle b;
   try{b=c.getContentResolver().call(PROVIDER,"acquire_model_v2",id,null);}catch(RuntimeException e){throw new IOException("Model provider unavailable",e);}
   if(b==null)throw new IOException("Model not installed");
   String token=b.getString("token");var names=b.getStringArrayList("names");var hashes=b.getStringArrayList("sha256");long[] sizes=b.getLongArray("sizes");
   if(token==null||!token.matches("[A-Za-z0-9_-]{16,128}")||names==null||hashes==null||sizes==null||names.size()!=full.size()||hashes.size()!=full.size()||sizes.length!=full.size())throw new IOException("Invalid provider metadata");
   for(var p:full){int i=names.indexOf(p.name());if(i<0||sizes[i]!=p.bytes()||!p.sha().equals(hashes.get(i)))throw new IOException("Unexpected provider generation");}
   long needed=32_000_000L;for(var p:requested)needed+=p.bytes();
   if(c.getCacheDir().getUsableSpace()<needed)throw new IOException("Not enough cache space");
   Path tmp=Files.createTempDirectory(c.getCacheDir().toPath(),"rnnt-init-");scratch.add(tmp);
   for(var p:requested){
    Uri uri=PROVIDER.buildUpon().appendPath("v2").appendPath(token).appendPath(p.name()).build();
    File f=tmp.resolve(p.name()).toFile();
    try(var input=c.getContentResolver().openInputStream(uri)){
     if(input==null)throw new IOException("Missing model part");
     LapkiLocalSpeechStore.copyVerified(input,f,p.bytes(),p.sha(),()->false,q->{},true);
    }
    files.put(p.name(),f);
   }
  }
  @Override public void close(){for(Path p:scratch)try{clean(p,List.of(ENCODER,TOKENS,STOCK,PATCH));}catch(IOException ignored){}}
 }
}

