package ru.nanospora.fairykeyboard;
public class QwenProgressLeaseTest {
 public static void main(String[] args){
  var l=new QwenProgressLease();long first=l.begin();if(!l.owns(first))throw new AssertionError();
  if(!l.end(first)||l.owns(first)||l.end(first))throw new AssertionError();
  long second=l.begin();if(l.owns(first)||l.end(first)||!l.owns(second))throw new AssertionError();
  long third=l.begin();if(l.end(second)||!l.owns(third)||!l.end(third))throw new AssertionError();
  System.out.println("QWEN LEASE PASS: stale callback cannot clear newer request; cancellation/finish idempotent");
 }
}
