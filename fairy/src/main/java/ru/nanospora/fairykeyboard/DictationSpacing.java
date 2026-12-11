// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

/** Adds spaces only at external insertion seams; never changes characters emitted by ASR. */
final class DictationSpacing {
 private DictationSpacing(){}
 static boolean spaceBetween(String left,String right){
  if(left.isEmpty()||right.isEmpty())return false;
  int next=right.codePointAt(0),tail=left.codePointBefore(left.length());
  if(space(tail)||space(next))return false;
  if(Character.isLetterOrDigit(baseBefore(left,left.length()))&&Character.isLetterOrDigit(next))return true;
  if(!Character.isLetter(next))return false;

  int end=left.length();
  while(end>0&&closing(left.codePointBefore(end)))end-=Character.charCount(left.codePointBefore(end));
  if(end==0)return false;
  int marker=left.codePointBefore(end);
  if(!terminal(marker))return false;
  int markStart=end-Character.charCount(marker);
  while(markStart>0&&terminal(left.codePointBefore(markStart)))markStart-=Character.charCount(left.codePointBefore(markStart));
  if(markStart==0||!Character.isLetterOrDigit(baseBefore(left,markStart)))return false;
  String priorToken=tokenEndingAt(left,markStart),followingToken=tokenStartingAt(right);
  if(machineToken(priorToken)||machineToken(followingToken))return false;
  if(marker=='.'&&markStart==end-1){
   // A single dot before lowercase letters or known compact extensions is ambiguous (domains,
   // abbreviations and paths). A normal sentence start has a capital letter.
   if(!Character.isUpperCase(next)&&!Character.isTitleCase(next))return false;
   if(priorToken.codePointCount(0,priorToken.length())<2||latinExtension(followingToken))return false;
  }
  return true;
 }
 private static boolean space(int cp){return Character.isWhitespace(cp)||Character.isSpaceChar(cp);}
 private static boolean terminal(int cp){return cp=='.'||cp=='!'||cp=='?'||cp==0x2026||cp==0xff01||cp==0xff1f||cp==0x3002;}
 private static boolean closing(int cp){return cp==0xbb||cp==0x201d||cp==0x2019||cp=='"'||cp==')'||cp==']'||cp=='}';}
 private static int baseBefore(String text,int end){
  for(int i=end;i>0;){
   int cp=text.codePointBefore(i), kind=Character.getType(cp);
   if(kind!=Character.NON_SPACING_MARK&&kind!=Character.COMBINING_SPACING_MARK&&kind!=Character.ENCLOSING_MARK)return cp;
   i-=Character.charCount(cp);
  }
  return -1;
 }
 private static String tokenEndingAt(String text,int end){
  int i=end;while(i>0&&!space(text.codePointBefore(i)))i-=Character.charCount(text.codePointBefore(i));
  return text.substring(i,end);
 }
 private static String tokenStartingAt(String text){
  int i=0;while(i<text.length()&&!space(text.codePointAt(i)))i+=Character.charCount(text.codePointAt(i));
  return text.substring(0,i);
 }
 private static boolean machineToken(String token){
  String lower=token.toLowerCase(java.util.Locale.ROOT);
  return lower.startsWith("www.")||lower.indexOf('/')>=0||lower.indexOf('\\')>=0
      ||lower.indexOf('@')>=0||lower.indexOf('=')>=0||lower.indexOf('&')>=0
      ||lower.indexOf('_')>=0||lower.indexOf('#')>=0||lower.indexOf('%')>=0
      ||lower.matches(".*[\\p{L}\\p{N}]\\.[\\p{L}\\p{N}].*");
 }
 private static boolean latinExtension(String token){
  int end=0;while(end<token.length()&&Character.isLetterOrDigit(token.charAt(end)))end++;
  return end>0&&switch(token.substring(0,end).toLowerCase(java.util.Locale.ROOT)){
   case "txt","pdf","doc","docx","xls","xlsx","ppt","pptx","jpg","jpeg","png","webp",
        "gif","mp4","mkv","apk","zip","rar","exe","json","xml","html","js","css",
        "com","net","org","ru","io","app","dev"->true;
   default->false;
  };
 }
}
