package ru.nanospora.fairykeyboard;
import java.util.*;
import java.nio.file.*;
public class LlmParagraphTest {
 static int checks;
 static void ok(boolean v){checks++;if(!v)throw new AssertionError("check "+checks);}
 static void verify(String text,int expected){
  var parts=LlmEditChunks.split(text);ok(parts!=null);
  var restored=new StringBuilder();var a=new LlmEditChunks.Assembly(text,parts);int calls=0;
  for(var p:parts){
   restored.append(p.original());
   if(p.process()){calls++;ok(!p.core().contains("\n\n")&&!p.core().contains("\r\n\r\n")&&p.core().indexOf('\u2028')<0&&p.core().indexOf('\u2029')<0);a.append(p,p.core().replace("typo","corrected"));}
   else a.append(p,null);
  }
  ok(calls==expected);ok(restored.toString().equals(text));ok(a.finish().text().equals(text.replace("typo","corrected")));
 }
 public static void main(String[] args)throws Exception{
  verify("typo one.\n\nSecond typo.",2);
  verify("typo one.\r\n \t\r\nSecond typo.",2);
  verify("  typo one.\n\t \nSecond typo.\r",2);
  verify("typo one.\u2028Second typo.\u2029Third typo.",3);
  ok(LlmEditChunks.requiresBatch("a\n\nb"));ok(!LlmEditChunks.requiresBatch("a\nb"));ok(LlmEditChunks.requiresBatch("x `code` y"));
  verify("typo. Next typo.",1);verify("typo one.\nNext typo.",1);
  verify("typo "+("long words ".repeat(100))+"\n\nlast typo.",4);
  String code="typo before.\n```\nx = 12;\n```\nAfter typo.";
  verify(code,2);
  String fixture=Files.readString(Path.of(args[0]));
  var plan=LlmEditChunks.split(fixture);
  ok(plan.stream().filter(LlmEditChunks.Part::process).count()==7);
  ok(plan.stream().map(LlmEditChunks.Part::original).reduce("",String::concat).equals(fixture));
  var collapse = new LlmEditChunks.Assembly(fixture, plan);
  for(var part:plan)collapse.append(part,part.process()?part.core().replaceAll("\\s+"," "):null);
  ok(collapse.finish().text().split("\\r?\\n\\s*\\r?\\n",-1).length==7);
  ok(LlmEditChunks.split("line\n\n".repeat(65))==null);
  System.out.println("PARAGRAPH POLICY PASS: "+checks+" checks; fixture 7 calls, original exactly preserved");
 }
}
