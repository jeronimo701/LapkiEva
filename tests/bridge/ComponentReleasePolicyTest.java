package ru.nanospora.fairykeyboard;
import java.util.List;
public final class ComponentReleasePolicyTest {
 static int n;
 static void eq(Object a,Object b){++n;if(!java.util.Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
 static final String PIN="3a37ea3125032361ce32634241611cc217f7b167369487be575abf166db62d24";
 static final String HASH="f".repeat(64);
 static ComponentReleasePolicy.Asset asset(ComponentReleasePolicy.Component c,String tag,String state,long size,String digest){
  String name=c.repo+"-"+tag.substring(1)+c.suffix;return new ComponentReleasePolicy.Asset(name,state,"https://github.com/jeronimo701/"+c.repo+"/releases/download/"+tag+"/"+name,size,digest);
 }
 public static void main(String[] args){
  for(var c:ComponentReleasePolicy.Component.values()){
   var tag=c==ComponentReleasePolicy.Component.BAG?"v1.0.17":"v0.1.0";
   var a=asset(c,tag,"uploaded",76123456,"sha256:"+HASH);
   var r=ComponentReleasePolicy.resolve(c,tag,false,false,List.of(a));eq(r!=null,true);eq(r.digest(),HASH);eq(r.url(),a.url());
   eq(ComponentReleasePolicy.resolve(c,tag,true,false,List.of(a)),null);
   eq(ComponentReleasePolicy.resolve(c,tag,false,true,List.of(a)),null);
   eq(ComponentReleasePolicy.resolve(c,"latest",false,false,List.of(a)),null);
   eq(ComponentReleasePolicy.resolve(c,tag,false,false,List.of(a,a)),null);
   eq(ComponentReleasePolicy.resolve(c,tag,false,false,List.of(new ComponentReleasePolicy.Asset("Source.zip","uploaded",a.url(),a.size(),a.digest()))),null);
   eq(ComponentReleasePolicy.resolve(c,tag,false,false,List.of(new ComponentReleasePolicy.Asset(a.name(),"uploaded",a.url().replace("jeronimo701","other"),a.size(),a.digest()))),null);
   for(String state:new String[]{"uploaded","new","uploaded ",""})for(long size:new long[]{-1,0,1,76123456,ComponentReleasePolicy.MAX_APK,ComponentReleasePolicy.MAX_APK+1})
    for(String digest:new String[]{null,"","sha256:"+HASH,"sha256:"+"F".repeat(64),"sha256:bad","sha1:"+HASH})
     eq(ComponentReleasePolicy.resolve(c,tag,false,false,List.of(asset(c,tag,state,size,digest)))!=null,
       state.equals("uploaded")&&size>0&&size<=ComponentReleasePolicy.MAX_APK&&(digest==null||digest.isEmpty()||digest.matches("sha256:[a-fA-F0-9]{64}")));
   for(String url:new String[]{a.url(),"https://release-assets.githubusercontent.com/a?token=abc","https://objects.githubusercontent.com/a","https://github-releases.githubusercontent.com/a","http://release-assets.githubusercontent.com/a","https://release-assets.githubusercontent.com.evil.tld/a","https://release-assets.githubusercontent.com@evil.tld/a","https://github.com/other/repo","https://release-assets.githubusercontent.com:81/a","https://evil.tld/a","https://github.com/a#fragment",null})
    eq(ComponentReleasePolicy.deliveryUri(url,r),url!=null&&(url.equals(a.url())||url.equals("https://release-assets.githubusercontent.com/a?token=abc")||url.equals("https://objects.githubusercontent.com/a")||url.equals("https://github-releases.githubusercontent.com/a")));
   for(String pkg:new String[]{c.pkg,"ru.nanospora.fairykeyboard",null})for(String ver:new String[]{r.version(),"999.0.0",null})for(String signer:new String[]{PIN,"0".repeat(64),null})for(int count:new int[]{0,1,2})
     eq(ComponentReleasePolicy.identity(pkg,ver,signer,count,r),c.pkg.equals(pkg)&&r.version().equals(ver)&&PIN.equals(signer)&&count==1);
   eq(ComponentReleasePolicy.digestMatches(HASH,HASH),true);eq(ComponentReleasePolicy.digestMatches(null,HASH),true);
   eq(ComponentReleasePolicy.digestMatches(HASH,"0".repeat(64)),false);eq(ComponentReleasePolicy.digestMatches(null,null),false);
  }
  eq(ComponentReleasePolicy.sameOrNewer(10,9),false);eq(ComponentReleasePolicy.sameOrNewer(10,10),true);eq(ComponentReleasePolicy.sameOrNewer(10,11),true);eq(ComponentReleasePolicy.sameOrNewer(0,0),false);
  eq(TranslatorBridgePolicy.CERT_SHA256,PIN);
  var real=new ComponentReleasePolicy.Asset("EvaBag-1.0.15.apk","uploaded","https://github.com/jeronimo701/EvaBag/releases/download/v1.0.15/EvaBag-1.0.15.apk",2040881,"sha256:cee47635d191c87bfc725994bc154ddd4fc9d2b7bff2bb85a7f92927d0b3ccf6");
  var realResolved=ComponentReleasePolicy.resolve(ComponentReleasePolicy.Component.BAG,"v1.0.15",false,false,List.of(real));
  eq(realResolved!=null,true);eq(realResolved.size(),2040881L);eq(realResolved.digest(),"cee47635d191c87bfc725994bc154ddd4fc9d2b7bff2bb85a7f92927d0b3ccf6");
  eq(ComponentReleasePolicy.resolve(ComponentReleasePolicy.Component.TRANSLATOR,"v1.0.15",false,false,List.of(real)),null);
  var liveBag=new ComponentReleasePolicy.Asset("EvaBag-1.0.17.apk","uploaded","https://github.com/jeronimo701/EvaBag/releases/download/v1.0.17/EvaBag-1.0.17.apk",75838736,"sha256:ffd28a63a793d4167ccb266958c8476fc765673b07479ed8554f253f9542a5a1");
  var liveTranslator=new ComponentReleasePolicy.Asset("EvaTranslator-0.1.0-arm64.apk","uploaded","https://github.com/jeronimo701/EvaTranslator/releases/download/v0.1.0/EvaTranslator-0.1.0-arm64.apk",18117008,"sha256:e137de819e872de9198571990939b4fc63801ad67994d4f90ee7a9326ed03a95");
  var bag=ComponentReleasePolicy.resolve(ComponentReleasePolicy.Component.BAG,"v1.0.17",false,false,List.of(liveBag));
  var translator=ComponentReleasePolicy.resolve(ComponentReleasePolicy.Component.TRANSLATOR,"v0.1.0",false,false,List.of(liveTranslator));
  eq(bag!=null,true);eq(translator!=null,true);
  eq(bag.url(),liveBag.url());eq(translator.url(),liveTranslator.url());
  eq(bag.size(),75838736L);eq(translator.size(),18117008L);
  eq(bag.digest(),"ffd28a63a793d4167ccb266958c8476fc765673b07479ed8554f253f9542a5a1");
  eq(translator.digest(),"e137de819e872de9198571990939b4fc63801ad67994d4f90ee7a9326ed03a95");
  eq(ComponentReleasePolicy.identity("ru.nanospora.evabag","1.0.17",PIN,1,bag),true);
  eq(ComponentReleasePolicy.identity("ru.nanospora.evatranslator","0.1.0",PIN,1,translator),true);
  eq(ComponentReleasePolicy.identity("ru.nanospora.evatranslator","0.1.0",PIN,1,bag),false);
  eq(ComponentReleasePolicy.identity("ru.nanospora.evabag","1.0.17",PIN,1,translator),false);
  for(var provider:TranslatorBridgePolicy.Provider.values()) {
   eq(TranslatorBridgePolicy.trusted(provider,provider.pkg,provider.authority,true,true,true,true),true);
   eq(TranslatorBridgePolicy.validRequest("Привет","ru","en"),true);
   eq(TranslatorBridgePolicy.validRequest("Hello","en","ru"),true);
  }
  System.out.println("COMPONENT RELEASE PASS "+n+" assertions");
 }
}

