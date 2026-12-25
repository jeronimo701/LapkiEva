// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

import android.content.Context;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.system.ErrnoException;
import android.system.Os;
import android.system.OsConstants;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** Typed, read-only client for the pinned model catalog in Eva Bag. Off main thread. */
final class SharedLlmModels {
 private static final String PACKAGE = "ru.nanospora.evabag";
 private static final String AUTHORITY = PACKAGE + ".models";
 private static final String PERMISSION = PACKAGE + ".permission.READ_MODELS";
 private static final Uri ROOT = Uri.parse("content://" + AUTHORITY);
 private SharedLlmModels() {}
 enum Model {
  QWEN_2("qwen-2b","Qwen_Qwen3.5-2B-Q4_0.gguf",1296764000L),
  QWEN_08("qwen-08b","Qwen3.5-0.8B-Q4_0.gguf",563036064L),
  LFM_12("lfm-12b","LFM2.5-1.2B-Instruct-Q4_0.gguf",695751488L),
  LFM_035("lfm-350m","LFM2-350M-Q4_0.gguf",219306944L),
  QWEN_4("qwen-4b","Qwen3.5-4B-Q4_K_M.gguf",3032091584L);
  final String id, part;
  final long bytes;
  Model(String id,String part,long bytes){this.id=id;this.part=part;this.bytes=bytes;}
  Uri uri(){return ROOT.buildUpon().appendPath("v1").appendPath(id).appendPath(part).build();}
 }
 private static boolean verified(Context c){
  var pm=c.getPackageManager();
  var provider=pm.resolveContentProvider(AUTHORITY,0);
  return provider!=null && PACKAGE.equals(provider.packageName)
      && PERMISSION.equals(provider.readPermission)
      && c.checkSelfPermission(PERMISSION)==PackageManager.PERMISSION_GRANTED
      && pm.checkSignatures(c.getPackageName(), PACKAGE)==PackageManager.SIGNATURE_MATCH;
 }
 static List<Model> ready(Context c) {
  if(!verified(c))return List.of();
  try{
   var response=c.getContentResolver().call(ROOT,"list_ready_llm_v1",null,null);
   var ids=response==null?null:response.getStringArrayList("ready_ids");
   if(ids!=null){
    var all=new ArrayList<Model>();
    for(var model:Model.values())if(ids.contains(model.id))all.add(model);
    return List.copyOf(all);
   }
  }catch(SecurityException denied){return List.of();}
   catch(IllegalArgumentException|UnsupportedOperationException olderBag){/* probe only pinned URIs */}
  var all=new ArrayList<Model>();
  for(var model:Model.values()){
   try(var ignored=open(c,model)){all.add(model);}
   catch(IOException|SecurityException ignored){}
  }
  return List.copyOf(all);
 }
 static Model choose(List<Model> ready, String preferred) {
  if(preferred!=null&&!preferred.isEmpty()){
   for(var model:ready)if(model.id.equals(preferred))return model;
   return null; // Never silently substitute for an explicitly selected text model.
  }
  return ready.contains(Model.QWEN_2)?Model.QWEN_2:null;
 }
 static ParcelFileDescriptor open(Context c,Model model)throws IOException {
  if(!verified(c))throw new SecurityException("Model provider signature mismatch");
  var fd=c.getContentResolver().openFileDescriptor(model.uri(),"r");
  if(fd!=null){
   boolean accepted=false;
   try{
    int flags=Os.fcntlInt(fd.getFileDescriptor(),OsConstants.F_GETFL,0);
    var file=Os.fstat(fd.getFileDescriptor());
    accepted=DirectLlmRoute.safeDescriptor((flags&OsConstants.O_ACCMODE)==OsConstants.O_RDONLY,
       OsConstants.S_ISREG(file.st_mode),file.st_size,model.bytes);
    if(accepted)return fd;
   }catch(ErrnoException invalid){
    throw new IOException("Invalid model descriptor",invalid);
   }finally{
    if(!accepted)fd.close();
   }
  }
  throw new FileNotFoundException("Shared model is not installed or incomplete");
 }
}
