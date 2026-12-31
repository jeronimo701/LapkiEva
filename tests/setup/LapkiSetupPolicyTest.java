package ru.nanospora.fairykeyboard;
import java.util.List;
public final class LapkiSetupPolicyTest {
 static int n;
 static void eq(Object a,Object b){++n;if(!java.util.Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
 public static void main(String[] args) {
   for(int step=-50;step<=50;step++){
      int s=Math.min(5,Math.max(0,step));
      eq(LapkiSetupPolicy.normalize(step),s);eq(LapkiSetupPolicy.next(step),Math.min(5,s+1));eq(LapkiSetupPolicy.back(step),Math.max(0,s-1));
   }
   for(boolean fresh:new boolean[]{false,true})for(boolean seen:new boolean[]{false,true})for(boolean active:new boolean[]{false,true})for(boolean direct:new boolean[]{false,true})
      eq(LapkiSetupPolicy.autoOpen(fresh,seen,active,direct),!direct&&(active||(fresh&&!seen)));
   int s=0;for(int i=0;i<5;i++)s=LapkiSetupPolicy.next(s);eq(s,5);
   for(int i=0;i<5;i++)s=LapkiSetupPolicy.back(s);eq(s,0);
   String tag="v1.0.15",name="EvaBag-1.0.15.apk",url="https://github.com/jeronimo701/EvaBag/releases/download/v1.0.15/EvaBag-1.0.15.apk";
   String digest="sha256:cee47635d191c87bfc725994bc154ddd4fc9d2b7bff2bb85a7f92927d0b3ccf6";
   var good=new EvaBagReleasePolicy.Asset(name,"uploaded",url,2040000,digest);
   eq(EvaBagReleasePolicy.resolve(tag,false,false,List.of(good)),url);
   var next=new EvaBagReleasePolicy.Asset("EvaBag-1.0.16.apk","uploaded","https://github.com/jeronimo701/EvaBag/releases/download/v1.0.16/EvaBag-1.0.16.apk",2040000,digest);
   eq(EvaBagReleasePolicy.resolve("v1.0.16",false,false,List.of(next)),next.url());
   eq(EvaBagReleasePolicy.resolve(tag,true,false,List.of(good)),null);
   eq(EvaBagReleasePolicy.resolve(tag,false,true,List.of(good)),null);
   eq(EvaBagReleasePolicy.resolve(tag,false,false,List.of(good,good)),null);
   for(String badTag:new String[]{"v1x0x15","v1.0.15/../x","v1.0.15-preview","1.0.15","v1.0.16","v1.0.15?x"})
      eq(EvaBagReleasePolicy.resolve(badTag,false,false,List.of(good)),null);
   for(String badUrl:new String[]{url+"/",url+"?x",url.replace("https:","http:"),url.replace("github.com","github.com.example.net"),url.replace("jeronimo701","random"),url.replace("EvaBag-1.0.15.apk","other.apk")})
      eq(EvaBagReleasePolicy.resolve(tag,false,false,List.of(new EvaBagReleasePolicy.Asset(name,"uploaded",badUrl,2040000,digest))),null);
   for(long size:new long[]{0,-1,100000001})eq(EvaBagReleasePolicy.resolve(tag,false,false,List.of(new EvaBagReleasePolicy.Asset(name,"uploaded",url,size,digest))),null);
   for(String state:new String[]{"new","", "uploading"})eq(EvaBagReleasePolicy.resolve(tag,false,false,List.of(new EvaBagReleasePolicy.Asset(name,state,url,2040000,digest))),null);
   for(String badDigest:new String[]{"","sha256:abc","md5:"+digest.substring(7),null})eq(EvaBagReleasePolicy.resolve(tag,false,false,List.of(new EvaBagReleasePolicy.Asset(name,"uploaded",url,2040000,badDigest))),null);
   for(Boolean manual:new Boolean[]{null,false,true})for(boolean bag:new boolean[]{false,true})eq(SpeechModelsPolicy.preferLocal(manual,bag),manual!=null?manual:!bag);
   System.out.println("SETUP_AND_RELEASE_POLICY PASS "+n+" assertions");
 }
}
