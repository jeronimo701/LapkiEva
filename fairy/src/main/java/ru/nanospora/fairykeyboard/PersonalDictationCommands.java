// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PersonalDictationCommands {
 static final int MAX_LENGTH=280;
 private static final Pattern COMMAND=Pattern.compile(
   "(?iu)\\s*(?:(?:замени\\s+(?:слово\\s+)?)«([^»\\r\\n]+)»\\s+на\\s+«([^»\\r\\n]+)»|(?:убери\\s+(?:слово\\s+)?)«([^»\\r\\n]+)»)[\\t ]*(?:[.;]|\\R|$)");
 private static final Pattern PROTECTED=Pattern.compile("(?iu)://|\\bwww\\.|@|[«»\"]");
 private record Rule(String before,String after){}
 private static List<Rule> parse(String value){
  if(value.length()>MAX_LENGTH)throw new IllegalArgumentException();
  value=value.replaceAll("(?m)^[\\t ]*#.*(?:\\R|$)","");
  var matcher=COMMAND.matcher(value);
  var rules=new ArrayList<Rule>();
  int pos=0;
  while(matcher.find()){
   if(matcher.start()!=pos||rules.size()>=6)throw new IllegalArgumentException();
   String before=(matcher.group(1)==null?matcher.group(3):matcher.group(1)).strip();
   String after=matcher.group(2)==null?"":matcher.group(2).strip();
   if(before.isBlank()||before.codePoints().anyMatch(Character::isISOControl)
       ||after.codePoints().anyMatch(Character::isISOControl))throw new IllegalArgumentException();
   rules.add(new Rule(before,after));
   pos=matcher.end();
  }
  if(!value.substring(pos).isBlank())throw new IllegalArgumentException();
  return rules;
 }
 static String normalized(String value){parse(value);return value.strip();}
 static String apply(String source,String value){
  if(source.isBlank()||PROTECTED.matcher(source).find())return source;
  List<Rule> rules;
  try {rules=parse(value);}catch(IllegalArgumentException invalid){return source;}
  String text=source;
  for(Rule rule:rules){
   var pattern=Pattern.compile("(?iu)(?<![\\p{L}\\p{M}\\p{N}_])"+Pattern.quote(rule.before())
       +"(?![\\p{L}\\p{M}\\p{N}_])"+(rule.after().isEmpty()?"(?:,[\\t ]*|[\\t ]+)?":""));
   text=pattern.matcher(text).replaceAll(Matcher.quoteReplacement(rule.after()));
  }
  if(text.matches("(?s)[\\s\\p{P}]*"))return source;
  return text;
 }
}
