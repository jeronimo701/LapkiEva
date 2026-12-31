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
 static boolean expressive(String op){
  return "BUSINESS".equals(op)||"SHORT".equals(op)||"FRIENDLY".equals(op)||"BIBLICAL".equals(op)||"YODA".equals(op)||"STONE".equals(op);
 }
 /** Dominant script: 1 Cyrillic, 2 Latin, 0 mixed/other. */
 static int dominantScript(String s){
  int cyr=0,lat=0,other=0;
  for(int cp:s.codePoints().toArray())if(Character.isLetter(cp)){
   var script=Character.UnicodeScript.of(cp);
   if(script==Character.UnicodeScript.CYRILLIC)cyr++;
   else if(script==Character.UnicodeScript.LATIN)lat++;else other++;
  }
  if(cyr>=4&&cyr>=(lat+other)*2)return 1;
  if(lat>=4&&lat>=(cyr+other)*2)return 2;
  return 0;
 }
 private static final Pattern LATIN_WORD=Pattern.compile("(?<![\\p{L}\\p{N}_])[A-Za-z][A-Za-z0-9_+-]*(?![\\p{L}\\p{N}_])");
 private static List<String> styleTerms(String s,boolean cyrillic){
  var terms=new ArrayList<String>();var m=LATIN_WORD.matcher(s);
  while(m.find()){
   String t=m.group();
   if(cyrillic||t.matches("[A-Z][A-Z0-9_+-]{1,}")||t.matches("[A-Za-z][a-z0-9_+-]+[A-Z][A-Za-z0-9_+-]*"))terms.add(t);
  }
  return terms;
 }
 private static List<String> styleNumberTokens(List<String> tokens){
  var out=new ArrayList<String>();
  for(String token:tokens){
   if(token.matches("[0-9]{1,3}(?:\\.[0-9]{1,3}){3}:[0-9]{1,5}")){
    int colon=token.lastIndexOf(':');out.add(token.substring(0,colon));out.add(token.substring(colon+1));
   }else out.add(token);
  }
  return out;
 }
 private static boolean containsMultiset(List<String> required,List<String> supplied){
  var remaining=new ArrayList<>(supplied);for(String t:required)if(!remaining.remove(t))return false;return true;
 }
 private static boolean sameMultiset(List<String> a,List<String> b){
  var x=new ArrayList<>(a);var y=new ArrayList<>(b);java.util.Collections.sort(x);java.util.Collections.sort(y);return x.equals(y);
 }
 /** The original Qwen limit/validation remains unchanged. */
 static String validate(String original,String output,String operation){
  if(!acceptsInput(original))return null;
  return validateBounded(original,output,operation,1080);
 }
 /** Only Google whole-text mode may use a larger budget, never Qwen or styles. */
 static boolean acceptsWholeTranslationInput(String text){
  return text!=null&&!text.isBlank()&&text.length()<=LlmEditChunks.MAX_TOTAL&&!BAD.matcher(text).find()
    &&text.indexOf(96)<0&&MlKitTranslationPlan.wellFormed(text);
 }
 static String validateWholeTranslation(String original,String output,String operation){
  if(!TranslationEnginePolicy.translates(operation)||!acceptsWholeTranslationInput(original)
     ||output==null||output.indexOf(96)>=0||!MlKitTranslationPlan.wellFormed(output))return null;
  return validateBounded(original,output,operation,LlmEditChunks.MAX_TOTAL*2);
 }
 private static String validateBounded(String original,String output,String operation,int maximumOutput){
  if(output==null||operation==null)return null;
  String result=output.strip();
  if(result.isBlank()||result.length()>maximumOutput||BAD.matcher(result).find()||HEADER.matcher(result).find()||result.contains("\u0060\u0060"))return null;
  boolean toRu=operation.equals("EN_TO_RU"),toEn=operation.equals("RU_TO_EN");
  boolean translated=toRu||toEn;
  if(translated&&original.strip().equalsIgnoreCase(result))return null;
  var originalTokens=protectedTokens(original,translated);var resultTokens=protectedTokens(result,translated);
  if(expressive(operation)){
   int lang=dominantScript(original);
   if(lang!=0&&dominantScript(result)!=lang)return null;
   if(!sameMultiset(styleNumberTokens(originalTokens),styleNumberTokens(resultTokens)))return null;
   if(!containsMultiset(styleTerms(original,lang==1),styleTerms(result,lang==1)))return null;
   // An illustrative prompt must not supply people/objects absent in the actual text.
   if(lang==1){
    var source=original.toLowerCase(java.util.Locale.ROOT);
    var candidate=result.toLowerCase(java.util.Locale.ROOT);
    String[] exemplar=operation.equals("BIBLICAL")?new String[]{"путник","дожд"}:operation.equals("STONE")?new String[]{"плотник","стул"}:new String[0];
    for(String token:exemplar)if(candidate.contains(token)&&!source.contains(token))return null;
    // A radically shortened caveman rewrite can omit ordinary facts that are not numerical anchors.
    if(operation.equals("STONE")&&original.length()>=80&&result.length()*100L<original.length()*55L)return null;
   }
  }else if(!originalTokens.equals(resultTokens))return null;
  for(var marker:TIME)if(occurrences(marker,original)!=occurrences(marker,result))return null;
  if(translated){
   // Names, abbreviations, URLs and product codes may remain in their original script.
   String prose=FIXED.matcher(result).replaceAll(" ");
   if(!targetScript(prose,toRu))return null;
  }
  return result;
 }
}
