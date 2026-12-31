package ru.nanospora.fairykeyboard;
import java.util.concurrent.*;
import java.util.concurrent.atomic.*;
public class SpeechDownloadLeaseTest {
 static int n;
 static void ok(boolean b){n++;if(!b)throw new AssertionError("check "+n);}
 public static void main(String[] args)throws Exception {
  var lease=new SpeechDownloadLease();
  for(int i=0;i<1000;i++){
   long token=lease.claim();ok(token>0);ok(lease.owns(token));ok(!lease.stopped(token));
   ok(lease.claim()==0);ok(!lease.cancel(token-1));ok(!lease.stopped(token));
   ok(lease.cancel(token));ok(lease.stopped(token));ok(lease.claim()==0);
   ok(lease.finish(token));ok(!lease.owns(token));ok(lease.stopped(token));ok(!lease.finish(token));
  }
  var pool=Executors.newFixedThreadPool(16);
  for(int round=0;round<50;round++){
   var gate=new CountDownLatch(1);var win=new AtomicInteger();var chosen=new AtomicLong();
   var jobs=new java.util.ArrayList<Future<?>>();
   for(int i=0;i<16;i++)jobs.add(pool.submit(()->{try{gate.await();long token=lease.claim();if(token!=0){win.incrementAndGet();chosen.set(token);}}catch(InterruptedException e){throw new RuntimeException(e);}}));
   gate.countDown();for(var f:jobs)f.get();ok(win.get()==1);ok(lease.cancel(chosen.get()));ok(lease.finish(chosen.get()));
  }
  pool.shutdown();
  long old=lease.claim();ok(lease.finish(old));long fresh=lease.claim();ok(!lease.cancel(old));ok(!lease.stopped(fresh));ok(!lease.finish(old));ok(lease.owns(fresh));ok(lease.finish(fresh));
  System.out.println(n+" exclusive lease/cancel/stale action checks PASS");
 }
}
