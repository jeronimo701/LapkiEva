// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

import java.util.regex.Pattern;

/** Conservative Russian whole-word mask. Only outgoing dictation calls this filter. */
final class DictationProfanity {
 private DictationProfanity(){}
 private static final Pattern TOKEN=Pattern.compile("[\\p{L}\\p{M}\\p{N}_]+");
 private static Pattern rule(String value){
  return Pattern.compile(value,Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
 }
 private static final Pattern[] RULES={
  rule("бл(я)(?:д(?:ь|и|ью|ей|ям|ями|ях|ск[\\p{IsCyrillic}]*|ств[\\p{IsCyrillic}]*|ин[\\p{IsCyrillic}]*))?"),
  rule("(?:на|по|ни|до|за|пере|вы|о|при|от|у)?х(у)(?:й|я|ю|ем|е|и|ям|ями|ях|йн[\\p{IsCyrillic}]+|[её]в[\\p{IsCyrillic}]*|яч[\\p{IsCyrillic}]+|еть|яр[\\p{IsCyrillic}]+|[еи]т[\\p{IsCyrillic}]+)"),
  rule("(?:на|за|от|об|у|рас|раз|про|под|пере|в|вы|ис|с|при)?п(и)зд[\\p{IsCyrillic}]+"),
  rule("(?:вы|за|пере|про|разъ|въ|съ|на|у|подъ|по|отъ|надъ|довы|до|о|изъ|долбо)?([её])б(?:ан[\\p{IsCyrillic}]*|ат[\\p{IsCyrillic}]*|аш[\\p{IsCyrillic}]*|ал[\\p{IsCyrillic}]*|л[\\p{IsCyrillic}]*|н[\\p{IsCyrillic}]+|уч[\\p{IsCyrillic}]*|ищ[\\p{IsCyrillic}]*|ись|ется|ёт[\\p{IsCyrillic}]*|ут|у|ёшь|ешь)"),
  rule("(?:долбо|у|на|за|про|вы|отъ|съ|въ|разъ)([её])б"),
  rule("(ё)б"),
  rule("м(у)да(?:к|ки|ка|ку|ком|кам|ками|ках|ков|ч[\\p{IsCyrillic}]+)"),
  rule("с(у)к(?:а|и|е|у|ой|ою|ам|ами|ах)"),
  rule("п(и)дор(?:а|у|ом|е|ы|ов|ам|ами|ах)?")
 };
 enum Mode { OFF, PARTIAL, FULL_STARS, FULL_HASH, REPLACE;
  static Mode stored(String value, boolean legacy) {
   try{return value==null?(legacy?PARTIAL:OFF):valueOf(value);}
   catch(IllegalArgumentException invalid){return legacy?PARTIAL:OFF;}
  }
 }
 static final String DEFAULT_REPLACEMENT="[цензура]";
 static final int MAX_REPLACEMENT=128;
 static String validReplacement(String value){
  return value!=null&&!value.codePoints().allMatch(cp->Character.isWhitespace(cp)||Character.isSpaceChar(cp))&&value.length()<=MAX_REPLACEMENT
      &&value.codePoints().noneMatch(Character::isISOControl)?value:DEFAULT_REPLACEMENT;
 }
 static String apply(String text,boolean enabled){
  return apply(text,enabled?Mode.PARTIAL:Mode.OFF,DEFAULT_REPLACEMENT);
 }
 static String apply(String text,Mode mode,String replacement){
  if(mode==Mode.OFF||text.isEmpty())return text;
  var tokens=TOKEN.matcher(text);
  StringBuilder out=null;
  int copied=0;
  while(tokens.find()){
   if(tokens.end()-tokens.start()>80)continue;
   String word=tokens.group();
   for(Pattern rule:RULES){
    var match=rule.matcher(word);
    if(!match.matches())continue;
    if(out==null)out=new StringBuilder(text.length());
    if(mode==Mode.PARTIAL){
     int hide=tokens.start()+match.start(1);
     out.append(text,copied,hide).append('#');
     copied=tokens.start()+match.end(1);
    }else{
     out.append(text,copied,tokens.start());
     if(mode==Mode.REPLACE)out.append(validReplacement(replacement));
     else {
      // A combining stress mark is not an additional letter.
      int count=(int)word.codePoints().filter(cp->Character.getType(cp)!=Character.NON_SPACING_MARK
          &&Character.getType(cp)!=Character.COMBINING_SPACING_MARK
          &&Character.getType(cp)!=Character.ENCLOSING_MARK).count();
      for(int i=0;i<count;i++)out.append(mode==Mode.FULL_STARS?'*':'#');
     }
     copied=tokens.end();
    }
    break;
   }
  }
  return out==null?text:out.append(text,copied,text.length()).toString();
 }
}
