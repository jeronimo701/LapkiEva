package ru.nanospora.fairykeyboard;
public final class TranslatorStatusTest {
 static int n;
 static void eq(Object a,Object b){++n;if(!java.util.Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
 public static void main(String[]args){
  for(long raw:new long[]{-999,-1,0,1,10,1000000}) {
   long normalized=TranslatorBridgePolicy.normalizeTotal(raw);
   eq(normalized,raw<=0?-1L:raw);
   for(long bytes:new long[]{-1,0,1,100,1000001})
    eq(TranslatorBridgePolicy.validStatus(1,"downloading",bytes,normalized),normalized==-1||bytes<0||bytes<=normalized);
  }
  for(String op:new String[]{"download","cancel","delete","invalid",null})
   for(String state:TranslatorBridgePolicy.STATES)for(boolean ready:new boolean[]{false,true}){
    boolean expect="download".equals(op)&&(ready||java.util.Set.of("downloading","paused","stalled","error").contains(state))||
      "cancel".equals(op)&&(ready||java.util.Set.of("idle","cancelling","error").contains(state))||
      "delete".equals(op)&&!ready&&java.util.Set.of("idle","error").contains(state);
    eq(TranslatorBridgePolicy.operationObserved(op,state,ready),expect);
   }
  eq(TranslatorBridgePolicy.downloadable(true,false,"idle",false),true);
  eq(TranslatorBridgePolicy.downloadable(true,false,"idle",true),false);
  eq(TranslatorBridgePolicy.deletable(true,true,"ready",false,true),true);
  eq(TranslatorBridgePolicy.cancellable(true,false,"downloading",false),true);
  eq(TranslatorBridgePolicy.downloadable(true,true,"ready",false),false);
  System.out.println("TRANSLATOR_STATUS PASS "+n+" assertions");
 }
}
