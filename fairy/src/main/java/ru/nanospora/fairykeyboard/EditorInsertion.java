// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;
final class EditorInsertion {
 static final String ARROW=" → ", EQUALS=" = ", NEWLINE="\\n", PARAGRAPH="\\n\\n", TAB="\\t";
 record Edit(String text,int caret){}
 static Edit insert(String text,int start,int end,String token,int maxChars){
  if(start<0||end<start||end>text.length()||text.length()-(end-start)+token.length()>maxChars)return null;
  return new Edit(text.substring(0,start)+token+text.substring(end),start+token.length());
 }
 private EditorInsertion(){}
}
