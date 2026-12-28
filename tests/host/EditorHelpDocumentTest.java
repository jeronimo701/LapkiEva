package ru.nanospora.fairykeyboard;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
public final class EditorHelpDocumentTest {
 static int checks;
 static void eq(Object expected,Object actual){checks++;if(!java.util.Objects.equals(expected,actual))throw new AssertionError(checks+": "+expected+" != "+actual);}
 public static void main(String[] args) throws Exception{
  Path root=Path.of(args[0]);Path external=root.resolve("DEFAULT-RULES-1.1.22.md"),asset=root.resolve("fairy/src/main/assets/DEFAULT-RULES-1.1.22.md");
  eq(-1L,Files.mismatch(external,asset));
  String md=Files.readString(asset);var blocks=EditorHelpDocument.parse(md);
  var examples=blocks.stream().filter(b->b.kind()==EditorHelpDocument.Kind.EXAMPLE).map(EditorHelpDocument.Block::text).toList();
  eq(6,examples.size());
  eq(EditorExamples.TYPING,examples.get(0));
  eq(EditorExamples.DICTIONARY,examples.get(1));
  eq(EditorExamples.PERSONAL,examples.get(2));
  eq(LlmEditPrompt.defaultStyleTask("BIBLICAL"),examples.get(3));
  eq(LlmEditPrompt.defaultStyleTask("YODA"),examples.get(4));
  eq(LlmEditPrompt.defaultStyleTask("STONE"),examples.get(5));
  eq(4L,blocks.stream().filter(b->b.kind()==EditorHelpDocument.Kind.SECTION).count());
  eq(3L,blocks.stream().filter(b->b.kind()==EditorHelpDocument.Kind.SUBHEADING).count());
  int previous=0;
  for(int i=0;i<4;i++){
   int index=EditorHelpDocument.sectionIndex(blocks,i);
   eq(true,index>previous);
   eq(EditorHelpDocument.Kind.SECTION,blocks.get(index).kind());previous=index;
  }
  eq(0,EditorHelpDocument.sectionIndex(blocks,9));
  eq("# x\n\nx = \\[Aa]\n",EditorHelpDocument.parse("~~~text\n# x\n\nx = \\[Aa]\n\n~~~").get(0).text());
  eq(List.of(new EditorHelpDocument.Block(EditorHelpDocument.Kind.EXAMPLE,"")),EditorHelpDocument.parse("~~~text\n~~~"));
  eq(0,DictationDictionary.parse(examples.get(1)).count());
  eq("before",PersonalDictationCommands.apply("before",examples.get(2)));
  try {EditorHelpDocument.parse("~~~text\nx");throw new AssertionError("unclosed");}catch(IllegalArgumentException ok){checks++;}
  // Static integration guard, not an Android accessibility or screenshot test.
  String ui=Files.readString(root.resolve("fairy/src/main/java/ru/nanospora/fairykeyboard/FairySettings.kt"));
  for(int i=0;i<4;i++)eq(true,ui.contains("EditorHelpEntry("+i+")"));
  for(String token:List.of("Dialog(onDismissRequest = close","rememberLazyListState(initialFirstVisibleItemIndex","Modifier.weight(1f).fillMaxWidth()","softWrap=true","semantics { heading() }","clipboard?.setPrimaryClip","Копировать пример","TextButton(onClick=close"))
   eq(true,ui.contains(token));
  String dialog=ui.substring(ui.indexOf("private fun EditorHelpDialog"),ui.indexOf("private fun PersonalRulesMenu"));
  for(String forbidden:List.of("setPersonalRules","saveRules","prefs.edit","putString","draft =","draft="))eq(false,dialog.contains(forbidden));
  System.out.println("PASS "+checks+" exact help document, copy-block, section and static non-mutating UI integration assertions.");
 }
}
