// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;
import android.content.Context;
import android.content.SharedPreferences;
import java.util.HashMap;
import java.util.Map;
public final class DictationPreferencesTest {
 static int checks;
 static void check(boolean x){checks++;if(!x)throw new AssertionError("pref "+checks);}
 static final class Fake extends Context implements SharedPreferences {
  final Map<String,Object> m=new HashMap<>();
  public SharedPreferences getSharedPreferences(String name,int mode){check(name.equals("lapki_dictation_rules")&&mode==MODE_PRIVATE);return this;}
  public boolean getBoolean(String key,boolean fallback){return m.containsKey(key)?(Boolean)m.get(key):fallback;}
  public String getString(String key,String fallback){return m.containsKey(key)?(String)m.get(key):fallback;}
  public int getInt(String key,int fallback){return m.containsKey(key)?(Integer)m.get(key):fallback;}
  public Editor edit(){
   return new Editor(){
    final Map<String,Object> pending=new HashMap<>();
    public Editor putBoolean(String key,boolean value){pending.put(key,value);return this;}
    public Editor putString(String key,String value){pending.put(key,value);return this;}
    public Editor putInt(String key,int value){pending.put(key,value);return this;}
    public void apply(){m.putAll(pending);}
   };
  }
 }
 public static void main(String[] args){
  var c=new Fake();
  check(LapkiDictationSettings.maskMode(c)==DictationProfanity.Mode.OFF);
  check(LapkiDictationSettings.cleanup(c));
  c.m.put("mask_profanity",true);
  check(LapkiDictationSettings.maskMode(c)==DictationProfanity.Mode.PARTIAL);
  for(var mode:DictationProfanity.Mode.values()){
   LapkiDictationSettings.setMaskMode(c,mode);
   check(LapkiDictationSettings.maskMode(c)==mode);
   check(LapkiDictationSettings.mask(c)==(mode!=DictationProfanity.Mode.OFF));
  }
  c.m.put("mask_profanity_mode","bad");
  check(LapkiDictationSettings.maskMode(c)==DictationProfanity.Mode.PARTIAL);
  c.m.put("mask_profanity_mode",3);
  check(LapkiDictationSettings.maskMode(c)==DictationProfanity.Mode.PARTIAL);
  LapkiDictationSettings.setCleanup(c,false);
  check(!LapkiDictationSettings.cleanup(c));
  LapkiDictationSettings.setMaskMode(c,DictationProfanity.Mode.OFF);
  check(LapkiDictationSettings.transcript(c,"Я сказал: «Привет.",true).equals("Я сказал: «Привет."));
  LapkiDictationSettings.setCleanup(c,true);
  check(LapkiDictationSettings.transcript(c,"Я сказал: «Привет.",true).equals("Я сказал: «Привет»."));
  check(LapkiDictationSettings.transcript(c,"Я сказал: «Привет.",false).equals("Я сказал: «Привет."));
  LapkiDictationSettings.setMaskMode(c,DictationProfanity.Mode.REPLACE);
  LapkiDictationSettings.setMaskText(c,"[Заблокировано Роскомнадзором]");
  check(LapkiDictationSettings.maskText(c).equals("[Заблокировано Роскомнадзором]"));
  check(LapkiDictationSettings.transcript(c,"Я сказал: «Блядь.",true).equals("Я сказал: «[Заблокировано Роскомнадзором]»."));
  LapkiDictationSettings.setMaskText(c,"");
  check(LapkiDictationSettings.maskText(c).equals(DictationProfanity.DEFAULT_REPLACEMENT));
  c.m.put("mask_profanity_text",42);
  check(LapkiDictationSettings.maskText(c).equals(DictationProfanity.DEFAULT_REPLACEMENT));
  LapkiDictationSettings.setMaskMode(c,DictationProfanity.Mode.FULL_STARS);
  check(LapkiDictationSettings.transcript(c,"Сука",true).equals("****."));
  LapkiDictationSettings.setMaskMode(c,DictationProfanity.Mode.FULL_HASH);
  check(LapkiDictationSettings.transcript(c,"Сука",true).equals("####."));
  LapkiDictationSettings.setMask(c,false);
  check(LapkiDictationSettings.maskMode(c)==DictationProfanity.Mode.OFF);
  System.out.println("PASS "+checks+" preferences/migration/integration assertions (Android prefs host stub, not UI).");
 }
}
