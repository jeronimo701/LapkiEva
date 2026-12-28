// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;
import java.util.ArrayList;
import java.util.List;

/** The bundled Markdown is also the externally delivered document; code is copied verbatim. */
final class EditorHelpDocument {
 enum Kind { TITLE, SECTION, SUBHEADING, PARAGRAPH, EXAMPLE }
 record Block(Kind kind,String text) {}
 static List<Block> parse(String markdown) {
  List<Block> blocks=new ArrayList<>();
  StringBuilder text=new StringBuilder();
  boolean inCode=false;
  List<String> codeLines=new ArrayList<>();
  for(String line:markdown.split("\\r\\n|\\n|\\r",-1)) {
   if(inCode) {
    if(line.equals("~~~")) {
     blocks.add(new Block(Kind.EXAMPLE,String.join("\n",codeLines)));
     codeLines.clear(); inCode=false;
    } else codeLines.add(line);
    continue;
   }
   if(line.isBlank()||line.startsWith("# ")||line.startsWith("## ")||
     line.startsWith("### ")||line.equals("~~~text")) {
    if(text.length()>0) { blocks.add(new Block(Kind.PARAGRAPH,text.toString()));text.setLength(0); }
    if(line.equals("~~~text")) inCode=true;
    else if(line.startsWith("### "))blocks.add(new Block(Kind.SUBHEADING,line.substring(4)));
    else if(line.startsWith("## "))blocks.add(new Block(Kind.SECTION,line.substring(3)));
    else if(line.startsWith("# "))blocks.add(new Block(Kind.TITLE,line.substring(2)));
   } else append(text,line);
  }
  if(inCode)throw new IllegalArgumentException("Unclosed example");
  if(text.length()>0) blocks.add(new Block(Kind.PARAGRAPH,text.toString()));
  return List.copyOf(blocks);
 }
 private static void append(StringBuilder dst,String line) {
  if(dst.length()>0)dst.append('\n');
  dst.append(line);
 }
 static int sectionIndex(List<Block> blocks,int section) {
  for(int i=0;i<blocks.size();i++) if(blocks.get(i).kind()==Kind.SECTION&&section--==0)return i;
  return 0;
 }
}
