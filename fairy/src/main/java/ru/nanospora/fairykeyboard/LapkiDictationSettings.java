// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

import android.content.Context;
import android.content.SharedPreferences;
import ru.govorun.keyboard.DictationTermResult;

final class LapkiDictationSettings {
 private static final String SMART="smart_edges",PERIOD="finish_period",MASK="mask_profanity",RULES="rules",DICTIONARY="dictionary_enabled",PERSONAL="personal_commands";
 private static final String CLEANUP="cleanup_punctuation",MASK_MODE="mask_profanity_mode",MASK_TEXT="mask_profanity_text";
 private static SharedPreferences prefs(Context c){return c.getSharedPreferences("lapki_dictation_rules",Context.MODE_PRIVATE);}
 private static boolean flag(Context c,String key,boolean fallback){
  try{return prefs(c).getBoolean(key,fallback);}catch(ClassCastException bad){return fallback;}
 }
 static boolean smart(Context c){return flag(c,SMART,true);}
 static boolean period(Context c){return flag(c,PERIOD,true);}
 static boolean mask(Context c){return flag(c,MASK,false);}
 static boolean cleanup(Context c){return flag(c,CLEANUP,true);}
 static void setCleanup(Context c,boolean value){prefs(c).edit().putBoolean(CLEANUP,value).apply();}
 static DictationProfanity.Mode maskMode(Context c){
  try{return DictationProfanity.Mode.stored(prefs(c).getString(MASK_MODE,null),mask(c));}
  catch(ClassCastException bad){return DictationProfanity.Mode.stored(null,mask(c));}
 }
 static void setMaskMode(Context c,DictationProfanity.Mode mode){
  prefs(c).edit().putString(MASK_MODE,mode.name()).putBoolean(MASK,mode!=DictationProfanity.Mode.OFF).apply();
 }
 static String maskText(Context c){
  try{return DictationProfanity.validReplacement(prefs(c).getString(MASK_TEXT,DictationProfanity.DEFAULT_REPLACEMENT));}
  catch(ClassCastException bad){return DictationProfanity.DEFAULT_REPLACEMENT;}
 }
 static void setMaskText(Context c,String text){
  prefs(c).edit().putString(MASK_TEXT,DictationProfanity.validReplacement(text)).apply();
 }
 static int debugChunkSeconds(Context c){try{return LongDictationPcm.chunkSeconds(prefs(c).getInt("debug_chunk_seconds",60));}catch(ClassCastException bad){return 60;}}
 static void setDebugChunkSeconds(Context c,int v){prefs(c).edit().putInt("debug_chunk_seconds",LongDictationPcm.chunkSeconds(v)).apply();}
 static int durationMinutes(Context c){try{return LongDictationPcm.minutes(prefs(c).getInt("duration_minutes",LongDictationPcm.DEFAULT_MINUTES));}catch(ClassCastException bad){return LongDictationPcm.DEFAULT_MINUTES;}}
 static void setDurationMinutes(Context c,int v){prefs(c).edit().putInt("duration_minutes",LongDictationPcm.minutes(v)).apply();}
 static boolean pauseMusic(Context c){return flag(c,"pause_music",true);}
 static String microphoneMode(Context c){try{return prefs(c).getString("mic_mode","AUTO");}catch(ClassCastException bad){return "AUTO";}}
 static void setMicrophoneMode(Context c,String v){prefs(c).edit().putString("mic_mode",v).apply();}
 static void setPauseMusic(Context c,boolean v){prefs(c).edit().putBoolean("pause_music",v).apply();}
 static void setSmart(Context c,boolean v){prefs(c).edit().putBoolean(SMART,v).apply();}
 static void setPeriod(Context c,boolean v){prefs(c).edit().putBoolean(PERIOD,v).apply();}
 static void setMask(Context c,boolean v){setMaskMode(c,v?DictationProfanity.Mode.PARTIAL:DictationProfanity.Mode.OFF);}
 static boolean dictionaryEnabled(Context c){return flag(c,DICTIONARY,true);}
 static void setDictionaryEnabled(Context c,boolean v){prefs(c).edit().putBoolean(DICTIONARY,v).apply();}
 static boolean hasPersonalRules(Context c){return prefs(c).getString(PERSONAL,null)!=null;}
 static boolean hasRules(Context c){return prefs(c).getString(RULES,null)!=null;}
 static String personalRules(Context c){return prefs(c).getString(PERSONAL,"");}
 static void setPersonalRules(Context c,String value){
  String checked=PersonalDictationCommands.normalized(value);
  prefs(c).edit().putString(PERSONAL,checked).apply();
 }
 private record CachedDictionary(String source,DictationDictionary compiled){}
 private static volatile CachedDictionary cached;
 private static DictationDictionary compiledDictionary(String source){
  var old=cached;
  if(old!=null&&old.source().equals(source))return old.compiled();
  var next=DictationDictionary.parse(source);
  cached=new CachedDictionary(source,next);
  return next;
 }
 static String rules(Context c){return prefs(c).getString(RULES,"");}
 static synchronized boolean saveRules(Context c,String baseline,DictationDictionary d){
  if(!rules(c).equals(baseline))return false;
  prefs(c).edit().putString(RULES,d.text()).apply();return true;
 }
 static synchronized DictationTermResult addTerm(Context c,String term){
  if(term.isBlank()||term.length()>160||term.startsWith("#")
      ||term.indexOf('=')>=0||term.indexOf(',')>=0||term.contains(" → ")
      ||term.codePoints().anyMatch(Character::isISOControl))return DictationTermResult.INVALID;
  String saved=rules(c);
  try{
   var d=DictationDictionary.parse(saved);
   if(d.containsAlias(term))return DictationTermResult.ALREADY_PRESENT;
   var added=DictationDictionary.parse(saved+(saved.isBlank()||saved.endsWith("\n")?"":"\n")+term+" = "+(saved.startsWith(DictationDictionary.HEADER)?DictationDictionary.literalTarget(term):term));
   return saveRules(c,saved,added)?DictationTermResult.ADDED:DictationTermResult.FAILED;
  }catch(IllegalArgumentException bad){return DictationTermResult.FAILED;}
 }
 static String transcript(Context c,String audioText,boolean wholeResult){
  String result=audioText;
  String saved=rules(c);
  if(dictionaryEnabled(c)&&!saved.isEmpty())try{result=compiledDictionary(saved).apply(result);}catch(IllegalArgumentException alreadyInvalid){}
  result=DictationFinalPunctuation.clean(result,cleanup(c),wholeResult,period(c));
  // Finish the complete new result before replacement; legacy insertion keeps
  // applying its existing seam rules, which are idempotent with a terminal mark.
  if(wholeResult&&maskMode(c)!=DictationProfanity.Mode.PARTIAL&&maskMode(c)!=DictationProfanity.Mode.OFF)
   result=new DictationExpertRules(smart(c),period(c)).finish(result,true);
  return DictationProfanity.apply(result,maskMode(c),maskText(c));
 }
 static String insertion(Context context,String text,String left,String right){
  return DictationExpertRules.insert(text,left,right,smart(context),period(context));
 }
}
