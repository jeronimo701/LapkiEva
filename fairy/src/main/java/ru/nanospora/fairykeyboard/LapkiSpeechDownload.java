// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

import android.app.DownloadManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import java.io.IOException;
import java.util.UUID;

/** Downloads only the packaged public GigaAM archive, never text or recordings. */
final class LapkiSpeechDownload {
 static final SharedGiga.Speech MODEL=SharedGiga.Speech.GIGA4;
 static final int RUNNING=0, READY=1, FAILED=2, WAITING=3;
 private static final String KEY="download";
 private static final String MODEL_KEY="model_id";
 private static final String REINSTALL_KEY="reinstall";
 record Progress(int status,int percent) {}
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences("lapki_speech_download",0);}
 static long active(Context c){return prefs(c).getLong(KEY,-1);}
 static SharedGiga.Speech activeModel(Context c){String id=prefs(c).getString(MODEL_KEY,MODEL.id);for(var m:SharedGiga.Speech.values())if(m.id.equals(id))return m;return MODEL;}
 static boolean reinstall(Context c){return prefs(c).getBoolean(REINSTALL_KEY,false);}
 static synchronized long start(Context c)throws IOException{return start(c,MODEL,false);}
 static synchronized long start(Context c,SharedGiga.Speech speech,boolean replace)throws IOException{
  long old=active(c); if(old>=0){if(activeModel(c)!=speech)throw new IOException("Another download active");return old;}
  var model=LapkiLocalSpeechStore.pack(speech);
  if(c.getNoBackupFilesDir().getUsableSpace()<model.bytes()*2+model.installedBytes()+32_000_000L)
   throw new IOException("Not enough storage");
  var dm=c.getSystemService(DownloadManager.class); if(dm==null)throw new IOException("No system downloader");
  Uri address=Uri.parse(model.url().toString());
  if(!"https".equals(address.getScheme()))throw new IOException("Unsupported model source");
  var request=new DownloadManager.Request(address)
   .setTitle("Лапки Евы: "+speech.label)
   .setDescription("Модель для офлайн-диктовки")
   .setMimeType("application/x-bzip2")
   .setAllowedOverRoaming(false)
   .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
   .setDestinationInExternalFilesDir(c,Environment.DIRECTORY_DOWNLOADS,"gigaam-"+UUID.randomUUID()+".tar.bz2");
  long id=dm.enqueue(request);
  if(!prefs(c).edit().putLong(KEY,id).putString(MODEL_KEY,speech.id).putBoolean(REINSTALL_KEY,replace).commit()){dm.remove(id);throw new IOException("Cannot save download");}
  return id;
 }
 static Progress progress(Context c,long id){
  if(id<0||id!=active(c))return new Progress(FAILED,0);
  var dm=c.getSystemService(DownloadManager.class);if(dm==null)return new Progress(FAILED,0);
  try(Cursor r=dm.query(new DownloadManager.Query().setFilterById(id))){
   if(r==null||!r.moveToFirst())return new Progress(FAILED,0);
   int status=r.getInt(r.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
   long bytes=r.getLong(r.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
   long limit=LapkiLocalSpeechStore.pack(activeModel(c)).bytes();
   if(bytes>limit)return new Progress(FAILED,0);
   int percent=(int)Math.max(0,bytes*100/limit);
   if(status==DownloadManager.STATUS_SUCCESSFUL)return new Progress(READY,100);
   if(status==DownloadManager.STATUS_FAILED)return new Progress(FAILED,percent);
  if(status==DownloadManager.STATUS_PENDING||status==DownloadManager.STATUS_PAUSED)return new Progress(WAITING,percent);
   return new Progress(RUNNING,percent);
  }catch(RuntimeException ignored){return new Progress(FAILED,0);}
 }
 static Uri file(Context c,long id){
  var dm=c.getSystemService(DownloadManager.class);
  return dm==null||id!=active(c)?null:dm.getUriForDownloadedFile(id);
 }
 static synchronized void clear(Context c,long id){
  if(id<0||id!=active(c))return;
  prefs(c).edit().remove(KEY).remove(MODEL_KEY).remove(REINSTALL_KEY).commit();
  var dm=c.getSystemService(DownloadManager.class);
  if(dm!=null)try{dm.remove(id);}catch(RuntimeException ignored){}
 }
}
