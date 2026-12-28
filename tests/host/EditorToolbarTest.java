package ru.nanospora.fairykeyboard;
import java.awt.Font;
import java.awt.font.FontRenderContext;
import java.awt.geom.AffineTransform;
import java.nio.file.Path;
import java.nio.file.Files;
import java.util.List;
public final class EditorToolbarTest {
 static int checks;
 static void eq(Object a,Object b){checks++;if(!java.util.Objects.equals(a,b))throw new AssertionError(checks+" expected "+b+" got "+a);}
 static void ok(boolean b){eq(b,true);}
 public static void main(String[] args)throws Exception{
  String[] tokens={EditorInsertion.ARROW,EditorInsertion.EQUALS,EditorInsertion.NEWLINE,EditorInsertion.PARAGRAPH,EditorInsertion.TAB};
  String[] literal={" → "," = ","\\n","\\n\\n","\\t"};
  for(int i=0;i<tokens.length;i++){
   eq(tokens[i],literal[i]);
   var e=EditorInsertion.insert("abXYcd",2,4,tokens[i],100);
   eq(e.text(),"ab"+literal[i]+"cd");eq(e.caret(),2+literal[i].length());
   eq(EditorInsertion.insert("ab",0,0,tokens[i],100).caret(),literal[i].length());
   eq(EditorInsertion.insert("ab",2,2,tokens[i],100).text(),"ab"+literal[i]);
   eq(EditorInsertion.insert("ab",2,2,tokens[i],2),null);
  }
  eq(EditorInsertion.insert("ab",2,1,"X",100),null);
  eq(EditorInsertion.insert("ab",-1,0,"X",100),null);
  eq(EditorInsertion.insert("ab",0,3,"X",100),null);
  String h=DictationDictionary.HEADER+"\n";
  eq(DictationDictionary.parse(h+"слово = "+EditorInsertion.NEWLINE).apply("слово"),"\n");
  eq(DictationDictionary.parse(h+"слово = "+EditorInsertion.PARAGRAPH).apply("слово"),"\n\n");
  eq(DictationDictionary.parse(h+"слово = "+EditorInsertion.TAB).apply("слово"),"\t");
  eq(DictationDictionary.parse(h+"слово = \\n\\t\\n").apply("слово"),"\n\t\n");
  eq(DictationDictionary.parse(h+"слово = x\\n").apply("слово"),"x\\n");
  eq(DictationDictionary.parse(h+"слово = \\r").apply("слово"),"\\r");
  eq(DictationDictionary.parse(h+"IT = X [Aa]").apply("IT it"),"X it");
  eq(DictationDictionary.parse(h+"IT = X \\[Aa]").apply("IT it"),"X [Aa] X [Aa]");
  String ui=Files.readString(Path.of(args[0],"fairy/src/main/java/ru/nanospora/fairykeyboard/FairySettings.kt"));
  String dict=ui.substring(ui.indexOf("private fun DictationDictionaryMenu"),ui.indexOf("@Composable internal fun PeriodKeySettings"));
  String[] labels={"→ Замена","= Замена","[Aa] Регистр","↵ Строка","¶ Абзац","⇥ Табуляция"};
  for(String label:labels)ok(dict.contains("EditorChip(\""+label+"\""));
  for(String token:List.of("EditorInsertion.ARROW","EditorInsertion.EQUALS","EditorInsertion.NEWLINE","EditorInsertion.PARAGRAPH","EditorInsertion.TAB","::toggleCase","EditorInsertion.insert","TextRange(edit.caret())","Служебный заголовок — не удалять!"))
    ok(dict.contains(token));
  String toolbar=ui.substring(ui.indexOf("private fun EditorToolbar"),ui.indexOf("private fun EditorHelpEntry"));
  for(String token:List.of("FlowRow(","Arrangement.spacedBy(6.dp)","Arrangement.spacedBy(2.dp)","OutlinedButton(","minWidth = 48.dp, minHeight = 48.dp","softWrap = true","MaterialTheme.shapes.medium"))
   ok(toolbar.contains(token));
  ok(!dict.contains("Arrangement.SpaceEvenly"));
  String md=Files.readString(Path.of(args[0],"DEFAULT-RULES-1.1.22.md"));
  for(String token:List.of("НЕ удаляйте","НЕ убирайте #","первой строкой","\\[Aa]","\\n\\n","\\n\\t\\n"))ok(md.contains(token));
  // Desktop font-width proxy: no Android rendering claim. Simulate FlowRow greedy packing
  // at width and scale extremes; chips constrained to parent width and allowed to wrap.
  FontRenderContext frc=new FontRenderContext(new AffineTransform(),true,true);
  int fits=0;
  for(int screen:new int[]{280,320,360,412,480,600})for(float scale:new float[]{1f,1.3f,1.5f,2f}){
   int available=screen-24; double x=0;
   Font font=new Font("Segoe UI",Font.PLAIN,14).deriveFont(14*scale);
   for(String label:labels){
    double natural=Math.max(48,font.getStringBounds(label,frc).getWidth()+18);
    double width=Math.min(available,natural);
    if(x>0&&x+6+width>available)x=0;
    if(x>0)x+=6;
    ok(x+width<=available+0.01); x+=width; fits++;
   }
  }
  System.out.println("PASS "+checks+" toolbar insertion/syntax/header/static and "+fits+" desktop width proxy checks (not Android rendering).");
 }
}
