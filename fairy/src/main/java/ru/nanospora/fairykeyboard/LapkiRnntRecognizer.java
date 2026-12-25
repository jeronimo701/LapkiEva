// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

import ai.onnxruntime.*;
import android.content.Context;
import java.io.*;
import java.nio.FloatBuffer;
import java.nio.file.Files;
import java.util.*;

/**
 * PCM -> released Govorun encoder -> normal or GigaAM-Dev RNNT graph.
 * Algorithm adapted from Govorun v2.2.112 (MIT; see assets/licenses).
 * Used only on SharedGiga's serial worker.
 */
final class LapkiRnntRecognizer implements AutoCloseable {
 private final OrtEnvironment runtime;
 private final OrtSession encoder;
 private OrtSession decoder;
 private final List<String> pieces;
 private boolean dev;
 private boolean baseLocal,decoderLocal;
 private LapkiRnntRecognizer(OrtEnvironment runtime,OrtSession encoder,List<String> pieces){
  this.runtime=runtime;this.encoder=encoder;this.pieces=pieces;
 }
 private static OrtSession session(OrtEnvironment runtime,File file)throws OrtException{
  try(var options=new OrtSession.SessionOptions()){
   options.setIntraOpNumThreads(3);options.setInterOpNumThreads(1);
   options.addConfigEntry("session.intra_op.allow_spinning","0");
   return runtime.createSession(file.getAbsolutePath(),options);
  }
 }
 static LapkiRnntRecognizer open(Context c,boolean it)throws IOException,OrtException{
  try(var files=new LapkiRnntStore.OpenParts()){
   var base=it?List.of(LapkiRnntStore.ENCODER,LapkiRnntStore.TOKENS):List.of(LapkiRnntStore.ENCODER,LapkiRnntStore.TOKENS,LapkiRnntStore.STOCK);
   boolean baseLocal=files.add(c,LapkiRnntStore.BASE_ID,base);
   boolean decoderLocal=it?files.add(c,LapkiRnntStore.DEV_ID,List.of(LapkiRnntStore.PATCH)):baseLocal;
   var tokens=Files.readAllLines(files.file(LapkiRnntStore.TOKENS).toPath());
   if(tokens.size()!=1024)throw new IOException("Invalid vocabulary");
   var env=OrtEnvironment.getEnvironment();
   var enc=session(env,files.file(LapkiRnntStore.ENCODER));
   var rec=new LapkiRnntRecognizer(env,enc,tokens);
   try{
    rec.decoder=session(env,files.file(it?LapkiRnntStore.PATCH:LapkiRnntStore.STOCK));rec.dev=it;rec.baseLocal=baseLocal;rec.decoderLocal=decoderLocal;
    return rec;
   }catch(OrtException|IOException|RuntimeException|LinkageError failure){rec.close();throw failure;}
  }
 }
 boolean isDev(){return dev;}
 boolean preferredSource(boolean local){return baseLocal==local&&decoderLocal==local;}
 String sourceLabel(){return baseLocal==decoderLocal?(baseLocal?"Лапки":"Мешочек"):"Лапки + Мешочек";}
 void switchDecoder(Context c,boolean it)throws IOException,OrtException{
  if(dev==it&&decoder!=null)return;
  // Keep the one encoder; never retain both decoders.
  if(decoder!=null){decoder.close();decoder=null;}
  var part=it?LapkiRnntStore.PATCH:LapkiRnntStore.STOCK;
  try(var files=new LapkiRnntStore.OpenParts()){
   decoderLocal=files.add(c,it?LapkiRnntStore.DEV_ID:LapkiRnntStore.BASE_ID,List.of(part));
   decoder=session(runtime,files.file(part));dev=it;
  }
 }
 String decode(float[] samples)throws OrtException,IOException{
  if(samples.length<320)return "";
  if(decoder==null)throw new IOException("Decoder unavailable");
  try(var pcm=OnnxTensor.createTensor(runtime,FloatBuffer.wrap(samples),new long[]{1,1,samples.length});
      var encoded=encoder.run(Map.of("pcm",pcm))){
   var lengths=(OnnxTensor)encoded.get("encoded_len").orElseThrow();
   var projected=(OnnxTensor)encoded.get("head_outputs").orElseThrow();
   try(var result=decoder.run(Map.of("projected",projected,"lengths",lengths))){
    var ids=((OnnxTensor)result.get("tokens").orElseThrow()).getLongBuffer();
    if(ids.remaining()>48000)throw new IOException("Excessive token output");
    StringBuilder text=new StringBuilder();
    while(ids.hasRemaining()){long id=ids.get();if(id<0||id>=pieces.size())throw new IOException("Invalid token");text.append(pieces.get((int)id));}
    return text.toString().replace((char)0x2581,' ').trim();
   }
  }
 }
 @Override public void close(){
  if(decoder!=null){try{decoder.close();}catch(OrtException|RuntimeException ignored){}decoder=null;}
  try{encoder.close();}catch(OrtException|RuntimeException ignored){}
 }
}

