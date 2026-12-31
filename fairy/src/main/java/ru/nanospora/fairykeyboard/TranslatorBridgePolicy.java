// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;
import java.util.Set;
/** Versioned local translator extension protocol, independent of any engine library. */
final class TranslatorBridgePolicy {
 enum Provider {
  TRANSLATOR("translator","ru.nanospora.evatranslator","Переводчик Евы"),
  BAG("bag","ru.nanospora.evabag","Мешочек Евы");
  final String id,pkg,authority,permission,label;
  Provider(String id,String pkg,String label){this.id=id;this.pkg=pkg;this.label=label;authority=pkg+".provider";permission=pkg+".permission.TRANSLATE";}
 }
 static Provider provider(String value){return "bag".equals(value)?Provider.BAG:Provider.TRANSLATOR;}
 static final String PACKAGE="ru.nanospora.evatranslator";
 static final String AUTHORITY=PACKAGE+".provider";
 static final String PERMISSION=PACKAGE+".permission.TRANSLATE";
 static final String CERT_SHA256="3a37ea3125032361ce32634241611cc217f7b167369487be575abf166db62d24";
 static final int PROTOCOL=1,MAX_INPUT=16000,MAX_OUTPUT=64000;
 static final Set<String> STATES=Set.of("idle","checking","downloading","paused","stalled","ready","error","cancelling");
 static boolean trusted(String pkg,String authority,boolean exported,boolean matchingSigner,boolean pinned,boolean permission){
  return trusted(Provider.TRANSLATOR,pkg,authority,exported,matchingSigner,pinned,permission);
 }
 static boolean trusted(Provider provider,String pkg,String authority,boolean exported,boolean matchingSigner,boolean pinned,boolean permission){
  return provider!=null&&provider.pkg.equals(pkg)&&provider.authority.equals(authority)&&exported&&matchingSigner&&pinned&&permission;
 }
 static boolean validDirection(String source,String target){return ("ru".equals(source)&&"en".equals(target))||("en".equals(source)&&"ru".equals(target));}
 static boolean validRequest(String text,String source,String target){
  return text!=null&&!text.isBlank()&&text.length()<=MAX_INPUT&&validDirection(source,target)&&MlKitTranslationPlan.wellFormed(text);
 }
 static boolean validOutput(String text){return text!=null&&!text.isBlank()&&text.length()<=MAX_OUTPUT&&MlKitTranslationPlan.wellFormed(text);}
 static long normalizeTotal(long total){return total<=0?-1:total;}
 static boolean operationObserved(String method,String state,boolean ready){
  if(method==null||state==null)return false;
  switch(method){
   case "download": return ready||"downloading".equals(state)||"paused".equals(state)||"stalled".equals(state)||"error".equals(state);
   case "cancel": return "idle".equals(state)||"cancelling".equals(state)||"error".equals(state)||ready;
   case "delete": return !ready&&("idle".equals(state)||"error".equals(state));
   default:return false;
  }
 }
 static boolean validStatus(int protocol,String state,long bytes,long total){
  return protocol==PROTOCOL&&state!=null&&STATES.contains(state)&&bytes>=-1&&(total==-1||total>0&&(bytes<0||total>=bytes));
 }
 static boolean ready(boolean ok,int protocol,boolean ru,boolean en,String state){
  return ok&&protocol==PROTOCOL&&ru&&en&&"ready".equals(state);
 }
 static boolean busy(String state){return "checking".equals(state)||"downloading".equals(state)||"paused".equals(state)||"stalled".equals(state)||"cancelling".equals(state);}
 static boolean downloadable(boolean checked,boolean ready,String state,boolean localMutation){
  return checked&&!ready&&!localMutation&&("idle".equals(state)||"error".equals(state));
 }
 static boolean cancellable(boolean checked,boolean ready,String state,boolean localMutation){
  return checked&&!ready&&!localMutation&&("downloading".equals(state)||"paused".equals(state)||"stalled".equals(state));
 }
 static boolean deletable(boolean checked,boolean ready,String state,boolean localMutation,boolean confirmed){
  return checked&&ready&&!localMutation&&"ready".equals(state)&&confirmed;
 }
 static long overhead(long roundTrip,long service){return service>=0&&service<=roundTrip?roundTrip-service:-1;}
 private TranslatorBridgePolicy(){}
}
