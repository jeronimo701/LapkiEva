// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;
import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.util.*;

public final class LongDictationRetryTest {
 static int checks;
 static void ok(boolean x){checks++;if(!x)throw new AssertionError("check "+checks);}
 static LongDictationPcm.Work range(int seconds,int ceiling){return new LongDictationPcm.Work(new LongDictationPcm.Segment(0,seconds*LongDictationPcm.BPS),ceiling);}
 public static void main(String[] args)throws Exception {
  ok(LongDictationPcm.chunkSeconds(30)==30);
  ok(LongDictationPcm.chunkSeconds(45)==30);
  ok(LongDictationPcm.chunkSeconds(60)==60);
  ok(LongDictationPcm.chunkSeconds(75)==60);
  ok(LongDictationPcm.chunkSeconds(90)==90);
  ok(LongDictationPcm.chunkSeconds(105)==90);
  ok(LongDictationPcm.chunkSeconds(120)==120);
  ok(LongDictationPcm.chunkSeconds(121)==60);
  ok(LongDictationPcm.chunkSeconds(0)==60);
  ok(LongDictationPcm.deadlineMs(true,120*32000)==180000);
  ok(LongDictationPcm.deadlineMs(false,120*32000)==90000);
  ok(LongDictationPcm.deadlineMs(true,60*32000)==90000);
  ok(LongDictationPcm.deadlineMs(false,60*32000)==45000);
  ok(LongDictationPcm.deadlineMs(true,30*32000)==90000);
  ok(LongDictationPcm.deadlineMs(false,60*32000+2)==45750);
  boolean invalid=false;try{LongDictationPcm.deadlineMs(true,120*32000+2);}catch(IllegalArgumentException e){invalid=true;}ok(invalid);
  ok(LongDictationPcm.nextCeiling(range(120,120))==90);
  ok(LongDictationPcm.nextCeiling(range(105,120))==90);
  ok(LongDictationPcm.nextCeiling(range(89,90))==60);
  ok(LongDictationPcm.nextCeiling(range(59,60))==30);
  ok(LongDictationPcm.nextCeiling(range(35,90))==30); // skip non-splitting thresholds
  ok(LongDictationPcm.nextCeiling(range(30,30))==0);
  ok(LongDictationPcm.nextCeiling(range(25,90))==0);
  Path file=Files.createTempFile(Path.of(args[0]),"retry-",".pcm");
  try(var pcm=new LongDictationPcm(new RandomAccessFile(file.toFile(),"rw"),15)){
   byte[] block=new byte[4096];Random rng=new Random(120);
   MessageDigest expected=MessageDigest.getInstance("SHA-256");
   int total=LongDictationPcm.cap(15);
   for(int pos=0;pos<total;){int n=Math.min(block.length,total-pos);rng.nextBytes(block);
    // Fixed quiet windows – verify cuts still preserve every input sample.
    for(int i=0;i<n;i+=2)if((pos+i)%(60*32000)>=59*32000){block[i]=0;block[i+1]=0;}
    pcm.append(block,n);expected.update(block,0,n);pos+=n;}
   for(int chosen:new int[]{30,60,90,120}){
    List<LongDictationPcm.Segment> plan=pcm.plan(chosen);
    int pos=0;for(var seg:plan){ok(seg.start()==pos);ok(seg.bytes()>0&&seg.bytes()<=chosen*32000);pos=seg.end();}
    ok(pos==total);
   }
   var pending=new ArrayList<>(LongDictationPcm.work(pcm.plan(120),120));
   var accepted=new ArrayList<LongDictationPcm.Segment>();
   var steps=new ArrayList<Integer>();var attempted=new HashSet<String>();
   int i=0,refinements=0;
   // Simulated inference errors at each level on second initial part.
   int failedStart=pending.get(1).segment().start();
   StringBuilder transcript=new StringBuilder();
   while(i<pending.size()){
    var item=pending.get(i);var seg=item.segment();
    ok(attempted.add(seg.start()+":"+seg.end()+":"+item.ceiling()));
    if(seg.start()==failedStart&&item.ceiling()>30){
     steps.add(item.ceiling());
     var smaller=pcm.smaller(item);
     ok(smaller.size()>=2);
     ok(smaller.get(0).segment().start()==seg.start());
     ok(smaller.get(smaller.size()-1).segment().end()==seg.end());
     int cursor=seg.start();for(var child:smaller){ok(child.segment().start()==cursor);ok(child.ceiling()<item.ceiling());cursor=child.segment().end();}ok(cursor==seg.end());
     pending.remove(i);pending.addAll(i,smaller);refinements++;continue;
    }
    ok(seg.bytes()<=item.ceiling()*32000);
    accepted.add(seg);LongDictationPcm.join(transcript,"слово"+seg.start());i++;
   }
   ok(steps.equals(List.of(120,90,60)));ok(refinements==3);
   MessageDigest received=MessageDigest.getInstance("SHA-256");int pos=0;
   for(var seg:accepted){ok(seg.start()==pos);received.update(pcm.read(seg));pos=seg.end();}
   ok(pos==total);ok(Arrays.equals(expected.digest(),received.digest()));
   ok(transcript.toString().split(" ").length==accepted.size());
   // Terminal failure at 30 seconds: no refinement, keep previous prefix exactly.
   var min=LongDictationPcm.work(pcm.plan(30),30);ok(pcm.smaller(min.get(0)).isEmpty());
   String prefix="готовая часть";ok(ru.govorun.keyboard.RecoveryTranscript.append("",prefix).equals(prefix));
  }finally{Files.deleteIfExists(file);}
  System.out.println("PASS "+checks+" checks: 1–15 min cap, 30/60/90/120, timeout ceilings, injected 120→90→60→30 failures, same span only, byte-exact coverage, no duplicates.");
 }
}
