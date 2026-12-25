// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Lossless partition: the model sees only whole, bounded prose fragments. */
final class LlmEditChunks {
 static final int MAX_INPUT=540, MAX_TOTAL=16000, MAX_CALLS=64;
 private static final Set<String> ABBR=Set.of("г","ул","д","кв","стр","им","рис","см","т","е","п","др","гг","mr","mrs","ms","dr","prof","etc","vs","fig","no","st","e","i");
 private LlmEditChunks(){}
 record Part(String original,String core,boolean process){
  String restore(String validated){
   if(!process||validated==null||validated.equals(core))return original;
   return original.substring(0,firstText(original))+validated+original.substring(lastText(original));
  }
 }
 record Result(String text,int failures,int protectedParts){}
 static final class Assembly{
  private final String original;
  private final List<Part> parts;
  private final StringBuilder result;
  private int next, failed, protectedCount;
  Assembly(String source,List<Part> plan){original=source;parts=plan;result=new StringBuilder(source.length());}
  void append(Part p,String validated){
   if(next>=parts.size()||p!=parts.get(next++))throw new IllegalStateException("invalid chunk order");
   if(!p.process){if(!p.core.isEmpty())protectedCount++;}else if(validated==null)failed++;
   result.append(p.restore(validated));
  }
  Result finish(){
   if(next!=parts.size())throw new IllegalStateException("incomplete edit");
   return new Result(result.toString(),failed,protectedCount);
  }
  Result preserveRest(){while(next<parts.size())append(parts.get(next),null);return finish();}
  Result abort(){int calls=0;for(Part p:parts)if(p.process)calls++;return new Result(original,calls,0);}
 }
 static boolean requiresBatch(String text){
  if(text==null||text.length()>MAX_INPUT)return true;
  var parts=split(text);if(parts==null)return true;
  int editable=0;
  for(Part part:parts){
   if(part.process())editable++;
   else if(!part.core().isEmpty())return true;
  }
  return editable>1;
 }
 static List<Part> split(String text){
  if(text==null||text.length()>MAX_TOTAL)return null;
  ArrayList<Part> list=new ArrayList<>();
  for(int pos=0;pos<text.length();){
   int opening=text.indexOf(96,pos);
   if(opening<0){prose(text.substring(pos),list);break;}
   if(opening>pos)prose(text.substring(pos,opening),list);
   int after=opening+1;
   while(after<text.length()&&text.charAt(after)==96)after++;
   String marker=text.substring(opening,after);
   int close=text.indexOf(marker,after);
   int end=close<0?text.length():close+marker.length();
   while(end<text.length()&&text.charAt(end)==96)end++;
   add(list,text.substring(opening,end),false);pos=end;
  }
  int calls=0;for(Part p:list)if(p.process)calls++;
  return calls>MAX_CALLS?null:List.copyOf(list);
 }
 private static boolean space(int c){return Character.isWhitespace(c)||Character.isSpaceChar(c);}
 private static int firstText(String s){int i=0;while(i<s.length()&&space(s.codePointAt(i)))i+=Character.charCount(s.codePointAt(i));return i;}
 private static int lastText(String s){int i=s.length();while(i>0&&space(s.codePointBefore(i)))i-=Character.charCount(s.codePointBefore(i));return i;}
 private static boolean wellFormed(String s){
  for(int i=0;i<s.length();i++){char c=s.charAt(i);if(Character.isHighSurrogate(c)){if(++i>=s.length()||!Character.isLowSurrogate(s.charAt(i)))return false;}else if(Character.isLowSurrogate(c))return false;}return true;
 }
 private static void add(ArrayList<Part> list,String exact,boolean allowed){
  if(exact.isEmpty())return;
  int a=firstText(exact),b=lastText(exact);
  String core=a<b?exact.substring(a,b):"";
  list.add(new Part(exact,core,allowed&&wellFormed(core)&&LlmEditPolicy.acceptsInput(core)));
 }
 /** Preserve blank-line paragraphs (and explicit Unicode separators) outside the model.
     A single wrapped line is not necessarily a new paragraph. Keep old call limits. */
 private static void prose(String s,ArrayList<Part> list){
  int from=0;
  for(int i=0;i<s.length();){
   int c=s.codePointAt(i);
   if(!space(c)){i+=Character.charCount(c);continue;}
   int start=i,breaks=0;
   while(i<s.length()&&space(s.codePointAt(i))){
    int cp=s.codePointAt(i);
    if(cp==13){breaks++;if(i+1<s.length()&&s.charAt(i+1)==10)i++;}
    else if(cp==10)breaks++;
    else if(cp==0x2028||cp==0x2029)breaks+=2;
    i+=Character.charCount(cp);
   }
   if(breaks<2)continue;
   if(start>from)paragraph(s.substring(from,start),list);
   add(list,s.substring(start,i),false);
   from=i;
  }
  if(from<s.length())paragraph(s.substring(from),list);
 }
 private static void paragraph(String s,ArrayList<Part> list){
  for(int pos=0;pos<s.length();){
   int first=pos;while(first<s.length()&&space(s.codePointAt(first)))first+=Character.charCount(s.codePointAt(first));
   if(first>pos){add(list,s.substring(pos,first),false);pos=first;}
   if(pos==s.length())break;
   int limit=Math.min(s.length(),pos+MAX_INPUT);
   if(limit<s.length()&&Character.isHighSurrogate(s.charAt(limit-1)))limit--;
   if(limit==s.length()){add(list,s.substring(pos),true);break;}
   int sentence=-1, paragraph=-1, word=-1;
   for(int i=pos;i<limit;){
    int cp=s.codePointAt(i);
    if(space(cp)){
     if(i>pos){word=i;if(cp=='\n'||cp=='\r')paragraph=i;if(sentenceEndsAt(s,pos,i))sentence=i;}
     while(i<limit&&space(s.codePointAt(i)))i+=Character.charCount(s.codePointAt(i));
    }else i+=Character.charCount(cp);
   }
   int boundary=Math.max(sentence,paragraph);
   if(boundary<0)boundary=word;
   if(space(s.codePointAt(limit))&&(sentenceEndsAt(s,pos,limit)||boundary<0))boundary=limit;
   if(boundary>pos){add(list,s.substring(pos,boundary),true);pos=boundary;}
   else{
    // Overlong indivisible token (URL, emoji cluster, code, etc.): preserve intact.
    int end=limit;while(end<s.length()&&!space(s.codePointAt(end)))end+=Character.charCount(s.codePointAt(end));
    add(list,s.substring(pos,end),false);pos=end;
   }
  }
 }
 private static boolean sentenceEndsAt(String s,int start,int end){
  int i=end;while(i>start&&"\"'»”’)]}".indexOf(s.charAt(i-1))>=0)i--;
  if(i<=start)return false;
  char last=s.charAt(i-1);if(last=='!'||last=='?'||last=='…')return true;if(last!='.')return false;
  int token=i-1;while(token>start&&Character.isLetter(s.codePointBefore(token)))token-=Character.charCount(s.codePointBefore(token));
  String previous=s.substring(token,i-1);
  return previous.codePointCount(0,previous.length())!=1&&!ABBR.contains(previous.toLowerCase(Locale.ROOT));
 }
}
