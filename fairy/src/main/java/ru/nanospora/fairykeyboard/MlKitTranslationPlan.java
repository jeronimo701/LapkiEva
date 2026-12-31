// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

import java.util.ArrayList;
import java.util.List;

/** Google-only text plan. Whole mode never divides ordinary prose by length.
 * Backtick code is isolated. Blank-line separators stay in the same SDK input.
 * Any malformed/unsafe prose rejects the complete whole-mode request. */
final class MlKitTranslationPlan {
 private MlKitTranslationPlan(){}
 static List<LlmEditChunks.Part> plan(String text,boolean split){
  if(split)return LlmEditChunks.split(text);
  if(text==null||text.length()>LlmEditChunks.MAX_TOTAL||!wellFormed(text))return null;
  ArrayList<LlmEditChunks.Part> list=new ArrayList<>();
  for(int pos=0;pos<text.length();){
   int opening=text.indexOf(96,pos);
   if(opening<0){
    if(!prose(text.substring(pos),list))return null;
    break;
   }
   if(opening>pos&&!prose(text.substring(pos,opening),list))return null;
   int after=opening+1;
   while(after<text.length()&&text.charAt(after)==96)after++;
   String marker=text.substring(opening,after);
   int close=text.indexOf(marker,after);
   int end=close<0?text.length():close+marker.length();
   while(end<text.length()&&text.charAt(end)==96)end++;
   if(!add(list,text.substring(opening,end),false))return null;
   pos=end;
  }
  int calls=0;for(var part:list)if(part.process())calls++;
  return calls>LlmEditChunks.MAX_CALLS?null:List.copyOf(list);
 }
 static String validate(String before,String candidate,String style,boolean split){
  if(candidate==null)return null;
  // Identical/proper-name input is allowed, just as in TEST5.
  if(candidate.trim().equals(before))return before;
  if(split)return LlmEditPolicy.validate(before,candidate,style);
  String validated=LlmEditPolicy.validateWholeTranslation(before,candidate,style);
  return validated==null?null:restoreParagraphs(before,validated);
 }
 private static boolean space(int c){return Character.isWhitespace(c)||Character.isSpaceChar(c);}
 private static int firstText(String s){int i=0;while(i<s.length()&&space(s.codePointAt(i)))i+=Character.charCount(s.codePointAt(i));return i;}
 private static int lastText(String s){int i=s.length();while(i>0&&space(s.codePointBefore(i)))i-=Character.charCount(s.codePointBefore(i));return i;}
 static boolean wellFormed(String s){
  for(int i=0;i<s.length();i++){char c=s.charAt(i);if(Character.isHighSurrogate(c)){if(++i>=s.length()||!Character.isLowSurrogate(s.charAt(i)))return false;}else if(Character.isLowSurrogate(c))return false;}
  return true;
 }
 private static boolean add(ArrayList<LlmEditChunks.Part> list,String exact,boolean allowed){
  if(exact.isEmpty())return true;
  int a=firstText(exact),b=lastText(exact);
  String core=a<b?exact.substring(a,b):"";
  boolean process=allowed&&!core.isEmpty();
  if(process&&!LlmEditPolicy.acceptsWholeTranslationInput(core))return false;
  list.add(new LlmEditChunks.Part(exact,core,process));
  return true;
 }
 /** A whole run is the full contiguous prose text, including multiple paragraphs. */
 private static boolean prose(String text,ArrayList<LlmEditChunks.Part> list){
  return add(list,text,true);
 }
 private record Boundary(int start,int end){}
 private static List<Boundary> boundaries(String text){
  ArrayList<Boundary> result=new ArrayList<>();
  for(int i=0;i<text.length();){
   int cp=text.codePointAt(i);
   if(!space(cp)){i+=Character.charCount(cp);continue;}
   int start=i,breaks=0;
   while(i<text.length()&&space(text.codePointAt(i))){
    cp=text.codePointAt(i);
    if(cp==13){breaks++;if(i+1<text.length()&&text.charAt(i+1)==10)i++;}
    else if(cp==10)breaks++;
    else if(cp==0x2028||cp==0x2029)breaks+=2;
    i+=Character.charCount(cp);
   }
   if(breaks>=2)result.add(new Boundary(start,i));
  }
  return result;
 }
 /** The model must preserve paragraph boundaries. Restore their original exact whitespace.
  * A changed count means the correspondence is unsafe: reject, never retry in split mode. */
 static String restoreParagraphs(String original,String translated){
  var source=boundaries(original);var target=boundaries(translated);
  if(source.size()!=target.size())return null;
  StringBuilder out=new StringBuilder(translated.length());
  int pos=0;
  for(int i=0;i<source.size();i++){
   var src=source.get(i);var dst=target.get(i);
   out.append(translated,pos,dst.start()).append(original,src.start(),src.end());
   pos=dst.end();
  }
  return out.append(translated,pos,translated.length()).toString();
 }
}
