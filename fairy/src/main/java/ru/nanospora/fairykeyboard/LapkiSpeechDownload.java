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
 static final int RUNNING=0, READY=1, FAILED=2;
 private static final String KEY="download";
 record Progress(int status,int percent) {}
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences("lapki_speech_download",0);}
 static long active(Context c){return prefs(c).getLong(KEY,-1);}
 static synchronized long start(Context c)throws IOException{
  long old=active(c); if(old>=0)return old;
  var model=LapkiLocalSpeechStore.pack(MODEL);
  if(c.getNoBackupFilesDir().getUsableSpace()<model.bytes()*2+model.installedBytes()+32_000_000L)
   throw new IOException("Not enough storage");
  var dm=c.getSystemService(DownloadManager.class); if(dm==null)throw new IOException("No system downloader");
  Uri address=Uri.parse(model.url().toString());
  if(!"https".equals(address.getScheme()))throw new IOException("Unsupported model source");
  var request=new DownloadManager.Request(address)
   .setTitle("Лапки Евы: GigaAM v4")
   .setDescription("Модель для офлайн-диктовки")
   .setMimeType("application/x-bzip2")
   .setAllowedOverRoaming(false)
   .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
   .setDestinationInExternalFilesDir(c,Environment.DIRECTORY_DOWNLOADS,"gigaam-"+UUID.randomUUID()+".tar.bz2");
  long id=dm.enqueue(request);
  if(!prefs(c).edit().putLong(KEY,id).commit()){dm.remove(id);throw new IOException("Cannot save download");}
  return id;
 }
 static Progress progress(Context c,long id){
  if(id<0||id!=active(c))return new Progress(FAILED,0);
  var dm=c.getSystemService(DownloadManager.class);if(dm==null)return new Progress(FAILED,0);
  try(Cursor r=dm.query(new DownloadManager.Query().setFilterById(id))){
   if(r==null||!r.moveToFirst())return new Progress(FAILED,0);
   int status=r.getInt(r.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
   long bytes=r.getLong(r.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
   long limit=LapkiLocalSpeechStore.pack(MODEL).bytes();
   if(bytes>limit)return new Progress(FAILED,0);
   int percent=(int)Math.max(0,bytes*100/limit);
   if(status==DownloadManager.STATUS_SUCCESSFUL)return new Progress(READY,100);
   if(status==DownloadManager.STATUS_FAILED)return new Progress(FAILED,percent);
   return new Progress(RUNNING,percent);
  }catch(RuntimeException ignored){return new Progress(FAILED,0);}
 }
 static Uri file(Context c,long id){
  var dm=c.getSystemService(DownloadManager.class);
  return dm==null||id!=active(c)?null:dm.getUriForDownloadedFile(id);
 }
 static synchronized void clear(Context c,long id){
  if(id<0||id!=active(c))return;
  prefs(c).edit().remove(KEY).commit();
  var dm=c.getSystemService(DownloadManager.class);
  if(dm!=null)try{dm.remove(id);}catch(RuntimeException ignored){}
 }
}
