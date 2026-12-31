// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

import java.util.List;
import java.util.Set;

/** Pure selection/presentation policy: no IO, downloads, deletions or preference writes. */
final class SpeechModelsPolicy {
 static final String CTC="gigaam-v4-ru-en", RNNT="gigaam-v4-rnnt", IT="gigaam-dev-it-decoder";
 static final List<String> CTC_ORDER=List.of(CTC,"gigaam-v3","gigaam-v3-punct","whisper-tiny");
 static boolean available(Set<String> local,Set<String> bag,String id){return local.contains(id)||bag.contains(id);}
 static boolean patchDownloadAllowed(Set<String> local,Set<String> bag){return available(local,bag,RNNT);}
 static String migrate(String selected,boolean rnnt,boolean busy,Set<String> local,Set<String> bag){
  if(!selected.isEmpty()||rnnt||busy)return "";
  if(available(local,bag,CTC))return CTC;
  if(available(local,bag,RNNT))return RNNT;
  for(String id:CTC_ORDER)if(available(local,bag,id))return id;
  return "";
 }
 enum Route { LOCAL, BAG, LOCAL_BACKUP, BAG_BACKUP, MISSING }
 static Route route(String id,boolean preferLocal,Set<String> local,Set<String> bag){
  if(preferLocal&&local.contains(id))return Route.LOCAL;
  if(!preferLocal&&bag.contains(id))return Route.BAG;
  if(local.contains(id))return Route.LOCAL_BACKUP;
  if(bag.contains(id))return Route.BAG_BACKUP;
  return Route.MISSING;
 }
 static String fallbackCtc(String preferred,boolean preferLocal,Set<String> local,Set<String> bag){
  if(CTC_ORDER.contains(preferred)&&available(local,bag,preferred))return preferred;
  for(Set<String> set:List.of(preferLocal?local:bag,preferLocal?bag:local))
   for(String id:CTC_ORDER)if(set.contains(id))return id;
  return "";
 }
 /** Default is EvaBag only if the compatible provider is present; an explicit choice always wins. */
 static boolean preferLocal(Boolean manualChoice,boolean bagProviderPresent){return manualChoice!=null?manualChoice:!bagProviderPresent;}
 private SpeechModelsPolicy(){}
}
