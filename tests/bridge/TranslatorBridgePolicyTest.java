package ru.nanospora.fairykeyboard;
public final class TranslatorBridgePolicyTest {
 static int n;
 static void eq(Object a,Object b){++n;if(!java.util.Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
 public static void main(String[] args) {
  for(String pkg:new String[]{TranslatorBridgePolicy.PACKAGE,"ru.nanospora.evatranslator","malicious",null})
   for(String auth:new String[]{TranslatorBridgePolicy.AUTHORITY,"ru.nanospora.evatranslator.provider","malicious.provider",null})
    for(boolean exp:new boolean[]{false,true})for(boolean same:new boolean[]{false,true})
     for(boolean pin:new boolean[]{false,true})for(boolean perm:new boolean[]{false,true})
      eq(TranslatorBridgePolicy.trusted(pkg,auth,exp,same,pin,perm),TranslatorBridgePolicy.PACKAGE.equals(pkg)&&TranslatorBridgePolicy.AUTHORITY.equals(auth)&&exp&&same&&pin&&perm);
  for(String source:new String[]{"ru","en","de","",null})for(String target:new String[]{"ru","en","de","",null})
   eq(TranslatorBridgePolicy.validDirection(source,target),"ru".equals(source)&&"en".equals(target)||"en".equals(source)&&"ru".equals(target));
  eq(TranslatorBridgePolicy.validRequest("Привет","ru","en"),true);
  eq(TranslatorBridgePolicy.validRequest("","ru","en"),false);eq(TranslatorBridgePolicy.validRequest(" ","ru","en"),false);
  eq(TranslatorBridgePolicy.validRequest("x".repeat(16000),"ru","en"),true);
  eq(TranslatorBridgePolicy.validRequest("x".repeat(16001),"ru","en"),false);
  eq(TranslatorBridgePolicy.validRequest("\uD800","ru","en"),false);
  eq(TranslatorBridgePolicy.validOutput("x".repeat(64000)),true);
  eq(TranslatorBridgePolicy.validOutput("x".repeat(64001)),false);
  eq(TranslatorBridgePolicy.validOutput(null),false);eq(TranslatorBridgePolicy.validOutput("\uDC00"),false);
  for(String state:new String[]{"idle","checking","downloading","paused","stalled","ready","error","cancelling","bad",null})
   for(int protocol:new int[]{-1,0,1,2})for(long bytes:new long[]{-1,0,1,100})for(long total:new long[]{-2,-1,0,1,100})
    eq(TranslatorBridgePolicy.validStatus(protocol,state,bytes,total),protocol==1&&state!=null&&TranslatorBridgePolicy.STATES.contains(state)&&bytes>=-1&&(total==-1||total>0&&(bytes<0||total>=bytes)));
  eq(TranslatorBridgePolicy.validStatus(1,"checking",-1,-1),true);eq(TranslatorBridgePolicy.validStatus(1,"downloading",-1,100),true);
  for(String state:TranslatorBridgePolicy.STATES)for(boolean checked:new boolean[]{false,true})for(boolean ready:new boolean[]{false,true})for(boolean active:new boolean[]{false,true})for(boolean confirmed:new boolean[]{false,true}){
   eq(TranslatorBridgePolicy.downloadable(checked,ready,state,active),checked&&!ready&&!active&&("idle".equals(state)||"error".equals(state)));
   eq(TranslatorBridgePolicy.cancellable(checked,ready,state,active),checked&&!ready&&!active&&("downloading".equals(state)||"paused".equals(state)||"stalled".equals(state)));
   eq(TranslatorBridgePolicy.deletable(checked,ready,state,active,confirmed),checked&&ready&&!active&&"ready".equals(state)&&confirmed);
  }
  for(int protocol: new int[]{0,1,2})for(boolean ok:new boolean[]{false,true})for(boolean ru:new boolean[]{false,true})for(boolean en:new boolean[]{false,true})for(String state:TranslatorBridgePolicy.STATES)
   eq(TranslatorBridgePolicy.ready(ok,protocol,ru,en,state),protocol==1&&ok&&ru&&en&&"ready".equals(state));
  for(long round:new long[]{0,1,10,1000})for(long service:new long[]{-1,0,1,10,1001})
   eq(TranslatorBridgePolicy.overhead(round,service),service>=0&&service<=round?round-service:-1L);
  eq(TranslationEnginePolicy.engine("mlkit"),TranslationEnginePolicy.EXTERNAL);
  eq(TranslationEnginePolicy.engine("translator"),TranslationEnginePolicy.EXTERNAL);
  eq(TranslationEnginePolicy.engine("garbage"),TranslationEnginePolicy.QWEN);
  eq(TranslationEnginePolicy.external(TranslationEnginePolicy.EXTERNAL,"RU_TO_EN"),true);
  eq(TranslationEnginePolicy.external(TranslationEnginePolicy.EXTERNAL,"GRAMMAR"),false);
  System.out.println("TRANSLATOR_BRIDGE_POLICY PASS "+n+" assertions");
 }
}
