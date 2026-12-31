// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

import android.content.Context;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.os.Bundle;
import java.util.ArrayList;
import java.util.List;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import com.k2fsa.sherpa.onnx.*;
import java.io.*;
import java.nio.file.Files;
import java.util.concurrent.*;
import java.util.function.Consumer;

/** Runs an installed speech model inside the IME using read-only files from Eva Bag. */
final class SharedGiga {
 private static final String AUTHORITY="ru.nanospora.evabag.models";
 private static final Uri ROOT=Uri.parse("content://"+AUTHORITY);
 private static final String PREF="eva_speech_model";
 enum Speech {
  GIGA4("gigaam-v4-ru-en","GigaAM v4 · русский и английский",64,
      new String[]{"model.int8.onnx","tokens.txt"},240292346L,841L),
  GIGA3("gigaam-v3","GigaAM v3",64,
      new String[]{"model.int8.onnx","tokens.txt"},224721476L,196L),
  PUNCT("gigaam-v3-punct","GigaAM v3 · с пунктуацией",64,
      new String[]{"encoder.int8.onnx","decoder.onnx","joiner.onnx","tokens.txt"},224570820L,4600132L,2712896L,13354L),
  WHISPER("whisper-tiny","Whisper Tiny",80,
      new String[]{"tiny-encoder.int8.onnx","tiny-decoder.int8.onnx","tiny-tokens.txt"},12937772L,89855401L,816730L);
  final String id,label;
  final int features;
  final String[] names;
  final long[] lengths;
  Speech(String id,String label,int features,String[] names,long... lengths){
   this.id=id;this.label=label;this.features=features;this.names=names;this.lengths=lengths;
  }
  Uri uri(int i){return ROOT.buildUpon().appendPath("v1").appendPath(id).appendPath(names[i]).build();}
 }
 static String selected(Context c){return c.getSharedPreferences(PREF,0).getString("id","");}
 static void select(Context c,String id){c.getSharedPreferences(PREF,0).edit().putString("id",id).apply();}
 static List<Speech> ready(Context c) {
  if(!providerInstalled(c))return List.of();
  try{
   Bundle response=c.getContentResolver().call(ROOT,"list_ready_speech_v1",null,null);
   ArrayList<String> ids=response==null?null:response.getStringArrayList("ready_ids");
   if(ids!=null){
    var all=new ArrayList<Speech>();
    for(var speech:Speech.values())if(ids.contains(speech.id))all.add(speech);
    return all;
   }
  } catch(SecurityException e){return List.of();}
    catch(RuntimeException ignored){/* older Eva Bag: probe its read-only installed model paths */}
  var all=new ArrayList<Speech>();
  for(var speech:Speech.values()){
   int i=speech.names.length-1;
   try(var fd=c.getContentResolver().openFileDescriptor(speech.uri(i),"r")){
    if(fd!=null&&fd.getStatSize()==speech.lengths[i])all.add(speech);
   }catch(IOException|RuntimeException ignored){}
  }
  return all;
 }
 private static Speech choose(List<Speech> available,String preferred){
  for(var speech:available)if(speech.id.equals(preferred))return speech;
  return available.isEmpty()?null:available.get(0);
 }
 private static final ScheduledThreadPoolExecutor WORK=new ScheduledThreadPoolExecutor(1,r->new Thread(r,"LapkiLocalAsr"));
 private static final Handler MAIN=new Handler(Looper.getMainLooper());
 private static OfflineRecognizer model;
 private static LapkiRnntRecognizer rnnt;
 private static Speech loadedSpeech;
 private static boolean loadedLocal,loadedPreference;
 private static String actualWarning;
 private static final Object USAGE=new Object();
 private static boolean voiceActive,mutationActive,decodeInFlight;
 static boolean beginVoice(){synchronized(USAGE){if(mutationActive||voiceActive||decodeInFlight)return false;voiceActive=true;return true;}}
 static void endVoice(){synchronized(USAGE){voiceActive=false;}}
 static boolean busy(){synchronized(USAGE){return voiceActive||mutationActive||decodeInFlight;}}
 @FunctionalInterface interface Mutation {void run()throws IOException;}
 static void mutateModels(Mutation action)throws IOException{
  synchronized(USAGE){if(voiceActive||mutationActive||decodeInFlight)throw new IOException("Dictation active");mutationActive=true;}
  Future<?> future=WORK.submit(()->{try{close();action.run();}finally{synchronized(USAGE){mutationActive=false;}}return null;});
  boolean interrupted=false;
  try{for(;;)try{future.get();return;}catch(InterruptedException e){interrupted=true;}}
  catch(ExecutionException e){if(e.getCause() instanceof IOException io)throw io;if(e.getCause() instanceof RuntimeException re)throw re;throw new IOException(e.getCause());}
  finally{if(interrupted)Thread.currentThread().interrupt();}
 }
 private static ScheduledFuture<?> idle;
 private static final long IDLE_SECONDS=90;

 static boolean hasLocalSpeech(Context c) {
  for (var model : Speech.values()) if (LapkiLocalSpeechStore.ready(c,model)) return true;
  return false;
 }
 static boolean useLocalSpeech(Context c) {
  var prefs=c.getSharedPreferences(PREF,0);
  return SpeechModelsPolicy.preferLocal(prefs.contains("use_local")?prefs.getBoolean("use_local",false):null,providerInstalled(c));
 }
 static void useLocalSpeech(Context c,boolean local) {
  c.getSharedPreferences(PREF,0).edit().putBoolean("use_local",local).apply();
 }
 static List<Speech> localReady(Context c) {
  var result=new ArrayList<Speech>();
  for (var model : Speech.values()) if (LapkiLocalSpeechStore.ready(c,model)) result.add(model);
  return result;
 }
 static boolean providerInstalled(Context c){
  var pm=c.getPackageManager();
  var info=pm.resolveContentProvider(AUTHORITY,0);
  return info!=null&&"ru.nanospora.evabag".equals(info.packageName)&&
    pm.checkSignatures(c.getPackageName(),info.packageName)==android.content.pm.PackageManager.SIGNATURE_MATCH&&
    c.checkSelfPermission("ru.nanospora.evabag.permission.READ_MODELS")==android.content.pm.PackageManager.PERMISSION_GRANTED;
 }
 static Future<?> prepare(Context c,String preferred) {
  if(!LapkiRnntStore.isRnnt(preferred)&&!providerInstalled(c)&&!hasLocalSpeech(c))return null;
  Context app=c.getApplicationContext();
  return WORK.submit(()->{try{open(app,preferred);}catch(IOException|RuntimeException|LinkageError ignored){close();}finally{expire();}});
 }
 // null indicates unavailable, an empty result is valid silence and does not invoke the fallback.
 // retrySmaller is true ONLY after loading a model and failing bounded inference.
 @FunctionalInterface interface RecognitionResult {void accept(String text,String warning,boolean retrySmaller);}
 static Future<?> recognize(Context c,String preferred,byte[] pcm,RecognitionResult result){
  if(!LapkiRnntStore.isRnnt(preferred)&&!providerInstalled(c)&&!hasLocalSpeech(c)){MAIN.post(()->result.accept(null,null,false));return null;}
  Context app=c.getApplicationContext();
  return WORK.submit(()->{
   String text=null, warning=null;
   boolean inferenceBegan=false,retrySmaller=false;
   synchronized(USAGE){decodeInFlight=true;}
   try {
    long start=SystemClock.elapsedRealtime();open(app,preferred);
    long loaded=SystemClock.elapsedRealtime();
    inferenceBegan=true;
    float[] samples=new float[pcm.length/2];
    for(int i=0,j=0;i<samples.length;i++,j+=2)samples[i]=(short)((pcm[j]&255)|(pcm[j+1]<<8))/32768f;
    text=decode(samples);warning=actualWarning;
    android.util.Log.i("LapkiLocalAsr","modelMs="+(loaded-start)+" decodeMs="+(SystemClock.elapsedRealtime()-loaded));
   } catch (IOException|RuntimeException|LinkageError e){
    close();
    if(inferenceBegan){
     retrySmaller=true;
     warning="Не удалось распознать часть записи.";
    }else if(LapkiRnntStore.isRnnt(preferred)){
     warning=LapkiRnntStore.IT.equals(preferred)?"IT недоступен; обычная модель":"RNNT недоступна; обычная модель";
     LapkiRnntStore.selectIt(app,false);
     float[] retry=new float[pcm.length/2];for(int i=0,j=0;i<retry.length;i++,j+=2)retry[i]=(short)((pcm[j]&255)|(pcm[j+1]<<8))/32768f;
     if(LapkiRnntStore.IT.equals(preferred))try{open(app,LapkiRnntStore.NORMAL);text=decode(retry);if(actualWarning!=null)warning+=" · "+actualWarning;}catch(IOException|RuntimeException|LinkageError ignored){close();}
     if(text==null){LapkiRnntStore.selectNormal(app,false);try{open(app,selected(app));text=decode(retry);if(actualWarning!=null)warning+=" · "+actualWarning;}catch(IOException|RuntimeException|LinkageError ignored){close();}}
    }
    android.util.Log.w("LapkiLocalAsr","Local model unavailable: "+e.getClass().getSimpleName());
   } catch(OutOfMemoryError lowMemory) {
    close();text=null;retrySmaller=inferenceBegan;warning="Недостаточно памяти для части диктовки. Уменьши её длительность.";
    android.util.Log.w("LapkiLocalAsr","Insufficient memory for bounded inference");
   } finally {synchronized(USAGE){decodeInFlight=false;}expire();}
   String delivered=text, msg=warning;boolean smaller=retrySmaller;MAIN.post(()->result.accept(delivered,msg,smaller));
  });
 }
 private static String decode(float[] samples)throws IOException{
  if(rnnt!=null)try{return rnnt.decode(samples);}catch(ai.onnxruntime.OrtException e){throw new IOException(e);}
  if(loadedSpeech==Speech.WHISPER&&samples.length>480000)throw new IOException("Whisper chunk exceeds 30s");
  var stream=model.createStream();try{stream.acceptWaveform(samples,16000);model.decode(stream);return model.getResult(stream).getText().trim();}finally{stream.release();}
 }
 private static void open(Context c,String preferred)throws IOException{
  actualWarning=null;
  boolean preferLocal=useLocalSpeech(c);
  if(LapkiRnntStore.isRnnt(preferred)){
   boolean it=LapkiRnntStore.IT.equals(preferred);
   if(!LapkiRnntStore.available(c,LapkiRnntStore.BASE_ID)||(it&&!LapkiRnntStore.available(c,LapkiRnntStore.DEV_ID)))throw new IOException("RNNT model missing");
   try{
    if(rnnt==null||loadedPreference!=preferLocal){close();rnnt=LapkiRnntRecognizer.open(c,it);}
    else rnnt.switchDecoder(c,it);
    loadedPreference=preferLocal;
    if(!rnnt.preferredSource(preferLocal))actualWarning="Источник недоступен: используется "+(it?"GigaAM-Dev (IT)":"GigaAM v4 RNNT")+" · "+rnnt.sourceLabel();
    return;
   }catch(ai.onnxruntime.OrtException e){close();throw new IOException(e);}
  }
  if(rnnt!=null)close();
  var local=localReady(c);var shared=ready(c);
  var first=preferLocal?local:shared;var second=preferLocal?shared:local;
  ArrayList<Speech> ordered=new ArrayList<>();
  if(!preferred.isEmpty())for(var speech:Speech.values())if(speech.id.equals(preferred))ordered.add(speech);
  for(var set:List.of(first,second))for(var speech:set)if(!ordered.contains(speech))ordered.add(speech);
  for(var speech:ordered)for(boolean useLocal:new boolean[]{preferLocal,!preferLocal}){
   if(!(useLocal?local:shared).contains(speech))continue;
   try{
    openCtc(c,speech,useLocal);
    if(useLocal!=preferLocal||(!preferred.isEmpty()&&!preferred.equals(speech.id)))
     actualWarning="Используется "+speech.label+" · "+(useLocal?"Лапки":"Мешочек")+" (выбранная модель или источник недоступны)";
    return;
   }catch(IOException|RuntimeException|LinkageError unavailable){close();}
  }
  close();throw new FileNotFoundException("No compatible model installed");
 }
 private static void openCtc(Context c,Speech speech,boolean local)throws IOException{
  if(model!=null&&loadedSpeech==speech&&loadedLocal==local)return;
  close();
  var staged=new ArrayList<ParcelFileDescriptor>();
  try{
   var paths=new ArrayList<String>();
   if(local){
    File folder=LapkiLocalSpeechStore.dir(c,speech);
    for(String name:speech.names)paths.add(new File(folder,name).getAbsolutePath());
   }else{
    long needed=32_000_000L;
    for(long n:speech.lengths)needed+=n;
    if(c.getCacheDir().getUsableSpace()<needed)throw new IOException("Not enough space for temporary ASR initialization");
    for(int i=0;i<speech.names.length;i++)staged.add(stage(c,speech.uri(i),speech.lengths[i]));
    for(var fd:staged)paths.add("/proc/self/fd/"+fd.getFd());
   }
   var m=new OfflineModelConfig();
   switch(speech){
    case GIGA4:
    case GIGA3: m.getNemo().setModel(paths.get(0));m.setModelType("nemo_ctc");break;
    case PUNCT:
     var t=m.getTransducer();
     t.setEncoder(paths.get(0));t.setDecoder(paths.get(1));t.setJoiner(paths.get(2));
     m.setModelType("nemo_transducer");break;
    case WHISPER:
     var w=m.getWhisper();
     w.setEncoder(paths.get(0));w.setDecoder(paths.get(1));w.setLanguage("ru");w.setTask("transcribe");
     m.setModelType("whisper");break;
   }
   m.setTokens(paths.get(paths.size()-1));m.setProvider("cpu");m.setNumThreads(3);
   var config=new OfflineRecognizerConfig();config.setModelConfig(m);
   config.setFeatConfig(new FeatureConfig(16000,speech.features,0f));config.setDecodingMethod("greedy_search");
   model=new OfflineRecognizer(null,config);
   loadedSpeech=speech;
   loadedLocal=local;
  } finally {for(var fd:staged)try{fd.close();}catch(IOException ignored){}}
 }
 // sherpa's Android API opens paths again. Android denies reopening another app's
 // private inode, even after a provider lends an FD. Use unlinked private scratch
 // in this process only, and close it as soon as the recognizer is initialized.
 private static ParcelFileDescriptor stage(Context c,Uri uri,long size)throws IOException{
  File temp=File.createTempFile("giga-init-", ".part", c.getCacheDir());
  try {
   ParcelFileDescriptor work=ParcelFileDescriptor.open(temp,ParcelFileDescriptor.MODE_READ_WRITE);
   boolean accepted=false;
   try{
    Files.delete(temp.toPath());
    try(InputStream source=c.getContentResolver().openInputStream(uri);
        OutputStream sink=new ParcelFileDescriptor.AutoCloseOutputStream(ParcelFileDescriptor.dup(work.getFileDescriptor()))) {
     if(source==null)throw new IOException("Model not installed");
     byte[] block=new byte[256*1024];long total=0;
     for(int n;(n=source.read(block))>=0;){
      if(n==0)continue;
      total+=n;if(total>size)throw new IOException("Invalid model length");
      sink.write(block,0,n);
     }
     if(total!=size)throw new IOException("Invalid model length");
    }
    accepted=true;return work;
   } finally {if(!accepted)work.close();}
  } finally {Files.deleteIfExists(temp.toPath());}
 }
 private static void expire(){if(idle!=null)idle.cancel(false);idle=WORK.schedule(SharedGiga::close,IDLE_SECONDS,TimeUnit.SECONDS);}
 private static void close(){
  if(rnnt!=null){rnnt.close();rnnt=null;}
  if(model!=null){try{model.release();}catch(RuntimeException|LinkageError ignored){}model=null;}
  loadedSpeech=null;
 }
}
