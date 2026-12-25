package ru.nanospora.fairykeyboard;
import java.util.*;
public class SpeechModelsPolicyTest {
 static int tests=0;
 static void ok(boolean v,String what){tests++;if(!v)throw new AssertionError(what);}
 static Set<String> set(int bits,List<String> ids){var r=new HashSet<String>();for(int i=0;i<ids.size();i++)if((bits&(1<<i))!=0)r.add(ids.get(i));return r;}
 public static void main(String[] args){
  var ids=new ArrayList<String>(SpeechModelsPolicy.CTC_ORDER);ids.add(SpeechModelsPolicy.RNNT);ids.add(SpeechModelsPolicy.IT);
  for(int l=0;l<64;l++)for(int b=0;b<64;b++){
   var local=set(l,ids);var bag=set(b,ids);var all=new HashSet<String>(local);all.addAll(bag);
   ok(SpeechModelsPolicy.patchDownloadAllowed(local,bag)==all.contains(SpeechModelsPolicy.RNNT),"IT needs base in either store");
   var migrate=SpeechModelsPolicy.migrate("",false,false,local,bag);
   String expected=all.contains(SpeechModelsPolicy.CTC)?SpeechModelsPolicy.CTC:all.contains(SpeechModelsPolicy.RNNT)?SpeechModelsPolicy.RNNT:SpeechModelsPolicy.CTC_ORDER.stream().filter(all::contains).findFirst().orElse("");
   ok(migrate.equals(expected),"Migration");
   ok(SpeechModelsPolicy.migrate("gigaam-v3",false,false,local,bag).isEmpty(),"Keep existing id");
   ok(SpeechModelsPolicy.migrate("",true,false,local,bag).isEmpty(),"Keep RNNT");
   ok(SpeechModelsPolicy.migrate("",false,true,local,bag).isEmpty(),"No migration while dictating");
   for(boolean preferLocal:new boolean[]{true,false}){
    var preferred=preferLocal?local:bag;var other=preferLocal?bag:local;
    for(String id:ids){
     var route=SpeechModelsPolicy.route(id,preferLocal,local,bag);
     var exp=preferred.contains(id)?(preferLocal?SpeechModelsPolicy.Route.LOCAL:SpeechModelsPolicy.Route.BAG):
        other.contains(id)?(preferLocal?SpeechModelsPolicy.Route.BAG_BACKUP:SpeechModelsPolicy.Route.LOCAL_BACKUP):SpeechModelsPolicy.Route.MISSING;
     ok(route==exp,"Source route");
     String fallback=SpeechModelsPolicy.fallbackCtc(id,preferLocal,local,bag);
     String e=SpeechModelsPolicy.CTC_ORDER.contains(id)&&all.contains(id)?id:
      SpeechModelsPolicy.CTC_ORDER.stream().filter(preferred::contains).findFirst().orElse(SpeechModelsPolicy.CTC_ORDER.stream().filter(other::contains).findFirst().orElse(""));
     ok(fallback.equals(e),"Fallback model");
    }
   }
  }
  ok(SpeechModelsPolicy.patchDownloadAllowed(Set.of(),Set.of(SpeechModelsPolicy.RNNT)),"Mixed base from Bag IT local");
  System.out.println("PASS "+tests+" pure policy assertions across 4096 source inventories");
 }
}
