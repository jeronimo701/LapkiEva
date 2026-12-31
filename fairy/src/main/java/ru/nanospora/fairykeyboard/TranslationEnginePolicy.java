// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;
final class TranslationEnginePolicy {
 static final String QWEN="qwen", EXTERNAL="translator", MLKIT=EXTERNAL;
 private TranslationEnginePolicy(){}
 static String engine(String value){return EXTERNAL.equals(value)||"mlkit".equals(value)?EXTERNAL:QWEN;}
 static boolean translates(String style){return "RU_TO_EN".equals(style)||"EN_TO_RU".equals(style);}
 static boolean external(String engine,String style){return EXTERNAL.equals(engine)&&translates(style);}
 static boolean google(String engine,String style){return external(engine,style);}
 static boolean available(String engine,String style,boolean qwen,boolean googleReady,boolean rules){
  if("CUSTOM".equals(style))return rules;
  if(external(engine,style))return googleReady;
  return qwen;
 }
 static boolean any(String engine,boolean qwen,boolean googleReady,boolean rules){
  return qwen||rules||(EXTERNAL.equals(engine)&&googleReady);
 }
}