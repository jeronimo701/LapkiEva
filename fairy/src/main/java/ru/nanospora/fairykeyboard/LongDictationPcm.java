// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;
import java.io.*;
import java.util.*;
/** Session-owned private PCM; one bounded inference segment in memory at a time. */
final class LongDictationPcm implements Closeable {
 static final int BPS=32000, MIN_MINUTES=1, MAX_MINUTES=15, DEFAULT_MINUTES=5, MAX_CHUNK=120*BPS, NOTE_LIMIT=60*BPS;
 private static final int FRAME=640, WINDOW=10;
 static int chunkSeconds(int value){return value>=30&&value<=120?(value/30)*30:60;}
 static long deadlineMs(boolean rnnt,int bytes){
  if(bytes<=0||bytes>MAX_CHUNK)throw new IllegalArgumentException("Invalid chunk");
  long seconds=(bytes+(long)BPS-1)/BPS;
  return (rnnt?90_000L:45_000L)*Math.max(60L,seconds)/60L;
 }
 record Work(Segment segment,int ceiling){}
 static List<Work> work(List<Segment> segments,int seconds){
  int limit=chunkSeconds(seconds);
  ArrayList<Work> result=new ArrayList<>();for(Segment s:segments)result.add(new Work(s,limit));return List.copyOf(result);
 }
 static int nextCeiling(Work failed){
  int next=failed.ceiling()-30;
  while(next>=30&&failed.segment().bytes()<=next*BPS)next-=30;
  return next>=30?next:0;
 }
 synchronized List<Work> smaller(Work failed)throws IOException{
  int next=nextCeiling(failed);
  if(next==0)return List.of();
  List<Segment> refined=planRange(failed.segment(),next);
  if(refined.size()<2)throw new IOException("Cannot split failed audio safely");
  return work(refined,next);
 }
 record Segment(int start,int end){int bytes(){return end-start;}}
 private final RandomAccessFile file;
 private final int limit; private int size; private boolean closed;
 static int minutes(int value){return value<MIN_MINUTES||value>MAX_MINUTES?DEFAULT_MINUTES:value;}
 static int cap(int value){return minutes(value)*60*BPS;}
 LongDictationPcm(File cache,int minutes)throws IOException{
  limit=cap(minutes); if(cache.getUsableSpace()<limit+1048576L)throw new IOException("Insufficient cache space for recording"); File tmp=File.createTempFile("lapki-session-", ".pcm",cache);
  RandomAccessFile opened=null;
  try{opened=new RandomAccessFile(tmp,"rw");
   // Android/Linux allows unlink while open: no abandoned audio file.
   if(!tmp.delete())throw new IOException("Cannot unlink private spool"); file=opened;
  }catch(IOException|RuntimeException e){if(opened!=null)opened.close();tmp.delete();throw e;}
 }
 LongDictationPcm(RandomAccessFile file,int minutes){this.file=file;limit=cap(minutes);}
 synchronized int size(){return size;}
 int limit(){return limit;}
 synchronized void append(byte[] b,int count)throws IOException{
  if(closed||count<0||count>b.length||count%2!=0||count>limit-size)throw new IOException("Invalid PCM append");
  file.seek(size);file.write(b,0,count);size+=count;
 }
 synchronized byte[] read(Segment s)throws IOException{
  if(closed||s.start()<0||s.end()>size||s.bytes()<=0||s.bytes()>MAX_CHUNK||s.start()%2!=0||s.end()%2!=0)throw new IOException("Invalid PCM range");
  byte[] b=new byte[s.bytes()];file.seek(s.start());file.readFully(b);return b;
 }
 synchronized byte[] note()throws IOException{
  if(closed||size<3200||size>NOTE_LIMIT)throw new IOException("Notebook PCM limit");
  byte[] b=new byte[size];file.seek(0);file.readFully(b);return b;
 }
 synchronized List<Segment> plan(int seconds)throws IOException{
  return planRange(new Segment(0,size),seconds);
 }
 private List<Segment> planRange(Segment span,int seconds)throws IOException{
  if(closed||span.start()<0||span.end()>size||span.start()>span.end()||span.start()%2!=0||span.end()%2!=0)throw new IOException("Invalid PCM span");
  ArrayList<Segment> result=new ArrayList<>();int start=span.start(), end=span.end(); int max=chunkSeconds(seconds)*BPS, min=max-6*BPS, target=max-BPS;
  while(end-start>max){
   // Seek quietest 200 ms window in the six seconds before the selected upper bound.
   // No overlap, gaps or text dedup: genuine repetitions are preserved.
   int latest=Math.min(start+max,end-2*BPS), earliest=start+min;
   int scanStart=earliest-WINDOW*FRAME/2, frames=(latest-scanStart)/FRAME+WINDOW/2;
   long[] energy=new long[frames];byte[] frame=new byte[FRAME];file.seek(scanStart);
   for(int i=0;i<frames;i++){file.readFully(frame);long e=0;
    for(int j=0;j<FRAME;j+=2){int x=(short)((frame[j]&255)|(frame[j+1]<<8));e+=(long)x*x;} energy[i]=e;}
   long sum=0,best=Long.MAX_VALUE;int cut=earliest,distBest=Integer.MAX_VALUE;
   for(int i=0;i<frames;i++){sum+=energy[i];if(i>=WINDOW)sum-=energy[i-WINDOW];if(i+1<WINDOW)continue;
    int c=scanStart+(i+1-WINDOW/2)*FRAME;if(c<earliest||c>latest)continue;
    int d=Math.abs(c-(start+target));if(sum<best||sum==best&&d<distBest){best=sum;distBest=d;cut=c;}}
   result.add(new Segment(start,cut));start=cut;
  }
  if(start<end)result.add(new Segment(start,end));return List.copyOf(result);
 }
 static void join(StringBuilder all,String part){String x=part.trim();if(x.isEmpty())return;if(all.length()>0)all.append(' ');all.append(x);}
 @Override public synchronized void close()throws IOException{if(!closed){closed=true;file.close();}}
}
