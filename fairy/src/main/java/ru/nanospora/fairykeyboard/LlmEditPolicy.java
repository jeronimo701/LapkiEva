// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Conservative preflight. Passing these checks is not a guarantee of preserved meaning. */
final class LlmEditPolicy {
 private LlmEditPolicy() {}
 private static final int RX=Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE;
 private static final Pattern BAD=Pattern.compile("(?i)<\\s*\\|[^<>]{0,32}\\|\\s*>|</?think\\s*>|[\\p{Cc}&&[^\\r\\n\\t]]|[\\u202A-\\u202E\\u2066-\\u2069\\uFFFD]");
 private static final Pattern HEADER=Pattern.compile("^(?:перевод|translated text|translation|перефразирование|rewritten text)\\s*[:：]",RX);
 private static final Pattern FIXED=Pattern.compile(
   "(?:https?://|www\\.)[^\\s<>\"«»]+|[\\p{L}\\p{N}._%+-]+@[\\p{L}\\p{N}.-]+\\.[\\p{L}]{2,}|(?<!\\p{L})[#@][\\p{L}\\p{N}_]+|[\\p{L}][\\p{L}\\p{N}_-]*[0-9][\\p{L}\\p{N}_-]*|[0-9]+(?:[.,:/-][0-9]+)*",RX);
 private static final String[] MARKERS={
   "today|сегодня","tomorrow|завтра","yesterday|вчера",
   "monday|понедельник[ауе]?", "tuesday|вторник[ауе]?", "wednesday|сред[ауыуе]",
   "thursday|четверг[ауе]?", "friday|пятниц[ауыуе]", "saturday|суббот[ауыуе]",
   "sunday|воскресень[еяю]", "never|никогда"
 };
 private static final Pattern[] TIME=java.util.Arrays.stream(MARKERS).map(
     s -> Pattern.compile("(?<![\\p{L}\\p{N}_])(?:"+s+")(?![\\p{L}\\p{N}_])",RX)).toArray(Pattern[]::new);
 static boolean acceptsInput(String s){
  return s!=null && !s.isBlank() && s.length()<=540 && !BAD.matcher(s).find();
 }
 private static List<String> protectedTokens(String text, boolean translated){
  var out=new ArrayList<String>();
  var matcher=FIXED.matcher(text);
  while(matcher.find()){
   String t=matcher.group();
   if(t.regionMatches(true,0,"http",0,4)||t.regionMatches(true,0,"www.",0,4))t=t.replaceFirst("[.,;!?]+$","");
   if(translated && t.matches("[0-9]+[.,][0-9]+"))t=t.replace(',','.');
   out.add(t);
  }
  return out;
 }
 private static int occurrences(Pattern p,String s){int n=0;var m=p.matcher(s);while(m.find())n++;return n;}
 private static boolean targetScript(String text,boolean russian){
  int target=0, other=0;
  for(int cp:text.codePoints().toArray()){
   var script=Character.UnicodeScript.of(cp);
   if(!Character.isLetter(cp))continue;
   if(script==(russian?Character.UnicodeScript.CYRILLIC:Character.UnicodeScript.LATIN))target++;
   else other++;
  }
  return target>0&&target>=other*3;
 }
 static String validate(String original,String output,String operation){
  if(!acceptsInput(original)||output==null||operation==null)return null;
  String result=output.strip();
  if(result.isBlank()||result.length()>1080||BAD.matcher(result).find()||HEADER.matcher(result).find()||result.contains("\u0060\u0060"))return null;
  boolean toRu=operation.equals("EN_TO_RU"),toEn=operation.equals("RU_TO_EN");
  boolean translated=toRu||toEn;
  if(translated&&original.strip().equalsIgnoreCase(result))return null;
  if(!protectedTokens(original,translated).equals(protectedTokens(result,translated)))return null;
  for(var marker:TIME)if(occurrences(marker,original)!=occurrences(marker,result))return null;
  if(translated){
   // Names, abbreviations, URLs and product codes may remain in their original script.
   String prose=FIXED.matcher(result).replaceAll(" ");
   if(!targetScript(prose,toRu))return null;
  }
  return result;
 }
}
