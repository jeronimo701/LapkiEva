package ru.nanospora.fairykeyboard;
public final class EditorRulesTest {
 static int checks;
 static void eq(Object a,Object b){checks++;if(!java.util.Objects.equals(a,b))throw new AssertionError(checks+" expected ["+b+"] got ["+a+"]");}
 static void truth(boolean x){eq(x,true);}
 static void invalid(String s){try{DictationDictionary.parse(s);throw new AssertionError("accepted invalid "+s);}catch(IllegalArgumentException ok){checks++;}}
 public static void main(String[] x){
  String h=DictationDictionary.HEADER+"\n";
  eq(DictationDictionary.parse(EditorExamples.DICTIONARY).count(),0);
  eq(PersonalDictationCommands.apply("пос центр слово паразит",EditorExamples.PERSONAL),"пос центр слово паразит");
  eq(PersonalDictationCommands.normalized(EditorExamples.PERSONAL),EditorExamples.PERSONAL);
  for(String target:new String[]{"X [Aa]","[Aa]","X \\[Aa]","\\[Aa]","\\\\[Aa]","X \\\\[Aa]","X [Aa] [Aa]","$1\\abc","\\n","\\t",""}) {
   var old=DictationDictionary.parse("тест = "+target);
   var migrated=DictationDictionary.parse(DictationDictionary.editorText(old.text()));
   eq(migrated.apply("ТЕСТ"),old.apply("ТЕСТ"));
   eq(DictationDictionary.parse(migrated.text()).apply("тест"),old.apply("тест"));
  }
  var d=DictationDictionary.parse(h+"ИТ, IT → Технологии [Aa]\nпос центр = POSCenter\nx = y\ny = z\na.b = $1\\x\nсброс = [Aa]");
  eq(d.apply("ИТ IT ит it Пос Центр x y a.b aXb сброс СБРОС"),"Технологии Технологии ит it POSCenter y z $1\\x aXb  СБРОС");
  eq(DictationDictionary.parse(d.text()).apply("ИТ ит"),"Технологии ит");
  eq(DictationDictionary.parse(h+"word = \\n\\t").apply("WORD"),"\n\t");
  eq(DictationDictionary.parse(h+"слово = X \\[Aa] [Aa]").apply("слово СЛОВО"),"X [Aa] СЛОВО");
  eq(DictationDictionary.parse(h+"слово = \\[Aa] [Aa]").apply("слово СЛОВО"),"[Aa] СЛОВО");
  eq(DictationDictionary.parse(h+"тест = A\nтест тест = B").apply("ТЕСТ тест"),"B");
  eq(DictationDictionary.parse(h+"тест = B [Aa]").merge(DictationDictionary.parse("старое = [Aa]")).apply("тест ТЕСТ СТАРОЕ"),"B ТЕСТ [Aa]");
  eq(DictationDictionary.parse("старое = [Aa]").merge(DictationDictionary.parse(h+"тест = B [Aa]")).apply("СТАРОЕ тест ТЕСТ"),"[Aa] B ТЕСТ");
  invalid(h+"тест = 1\nТЕСТ = 2 [Aa]");invalid(h+"нет разделителя");
  eq(PersonalDictationCommands.apply("пос центр и слово паразит","# inert\nзамени «пос центр» на «POSCenter»\nубери «слово паразит»"),"POSCenter и ");
  eq(PersonalDictationCommands.apply("a.b aXb","замени «a.b» на «$1\\x»"),"$1\\x aXb");
  eq(PersonalDictationCommands.apply("https://a.b","замени «a.b» на «X»"),"https://a.b");
  var prefs=new DictationPreferencesTest.Fake();
  eq(LapkiDictationSettings.hasRules(prefs),false);eq(LapkiDictationSettings.hasPersonalRules(prefs),false);
  eq(LapkiDictationSettings.rules(prefs),"");eq(LapkiDictationSettings.personalRules(prefs),"");
  truth(LapkiDictationSettings.saveRules(prefs,"",DictationDictionary.parse("тест = [Aa]")));
  truth(LapkiDictationSettings.hasRules(prefs));
  eq(LapkiDictationSettings.rules(prefs),"тест = [Aa]\n");
  String baseline=LapkiDictationSettings.rules(prefs);
  String draft=DictationDictionary.editorText(baseline);
  eq(LapkiDictationSettings.rules(prefs),baseline); // opening/cancelling never writes.
  truth(LapkiDictationSettings.saveRules(prefs,baseline,DictationDictionary.parse(draft)));
  eq(DictationDictionary.parse(LapkiDictationSettings.rules(prefs)).apply("ТЕСТ"),"[Aa]");
  eq(LapkiDictationSettings.saveRules(prefs,baseline,DictationDictionary.parse("")),false);
  truth(LapkiDictationSettings.saveRules(prefs,LapkiDictationSettings.rules(prefs),DictationDictionary.parse("")));
  eq(LapkiDictationSettings.hasRules(prefs),true);eq(LapkiDictationSettings.rules(prefs),"");
  LapkiDictationSettings.setPersonalRules(prefs,"");
  eq(LapkiDictationSettings.hasPersonalRules(prefs),true);eq(LapkiDictationSettings.personalRules(prefs),"");
  LapkiDictationSettings.setPersonalRules(prefs,EditorExamples.PERSONAL);
  eq(LapkiDictationSettings.personalRules(prefs),EditorExamples.PERSONAL);
  System.out.println("PASS "+checks+" editor parser, migration, literal, case and prefs checks.");
 }
}
