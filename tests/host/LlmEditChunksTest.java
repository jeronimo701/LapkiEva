// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;
import java.util.List;
import java.util.Random;
public class LlmEditChunksTest {
 private static int checks;
 private static void ok(boolean b){checks++;if(!b)throw new AssertionError("check "+checks);}
 private static List<LlmEditChunks.Part> verify(String text){
  var plan=LlmEditChunks.split(text);ok(plan!=null);
  StringBuilder exact=new StringBuilder();var a=new LlmEditChunks.Assembly(text,plan);
  for(var p:plan){
   exact.append(p.original());
   if(p.process()){
    ok(p.core().length()<=540);ok(LlmEditPolicy.acceptsInput(p.core()));
    ok(!Character.isLowSurrogate(p.core().charAt(0)));ok(!Character.isHighSurrogate(p.core().charAt(p.core().length()-1)));
   }
   a.append(p,p.process()?p.core():null);
  }
  ok(exact.toString().equals(text));ok(a.finish().text().equals(text));return plan;
 }
 public static void main(String[] args){
  String one="The first sentence is deliberately simple. ";
  String two="Second sentence includes Dr. Smith, 2026-12-25, https://example.org/a.b and 12.34. ";
  String mixed=(one+two).repeat(80);
  var plan=verify(mixed);ok(plan.size()>10);
  for(var p:plan)if(p.process()&&p.core().length()>10)ok(!p.core().endsWith("Dr."));
  String token="https://example.org/"+"x".repeat(700);
  var opaque=verify("Hello world. "+token+"  Next sentence.\n\n");
  ok(opaque.stream().anyMatch(p->!p.process()&&p.original().equals(token)));
  verify(("Привет 👩‍💻 e\u0301. 🎅 Что нового? \r\n\t").repeat(250));
  verify("a".repeat(539)+"😀"+" end");
  String tick=String.valueOf((char)96), code=tick.repeat(3)+"java\n"+("System.out.println(\"hello\");\n".repeat(50))+tick.repeat(3);
  var parts=verify("Before code. "+code+"\nAfter "+tick+"inline.call()"+tick+" and "+tick+"unclosed "+"a".repeat(900));
  ok(parts.stream().anyMatch(p->!p.process()&&p.original().equals(code)));
  ok(parts.stream().anyMatch(p->!p.process()&&p.original().equals(tick+"inline.call()"+tick)));
  var a=new LlmEditChunks.Assembly(mixed,plan);var first=plan.get(0);
  a.append(first,first.process()?first.core()+"!":null);var partial=a.preserveRest();
  ok(partial.text().endsWith(mixed.substring(first.original().length())));ok(partial.failures()>0);
  var b=new LlmEditChunks.Assembly(mixed,plan);ok(b.abort().text().equals(mixed));
  boolean rejected=false;try{b.append(plan.get(1),null);}catch(IllegalStateException expected){rejected=true;}ok(rejected);
  ok(LlmEditChunks.split("x".repeat(16001))==null);
  Random rnd=new Random(897);
  String[] words={"word","слово","Dr.","👍🏽","e\u0301","12.3","https://example.org/a.b","one.","д.","🎉","a".repeat(550)};
  for(int n=0;n<2500;n++){
   StringBuilder t=new StringBuilder();for(int j=0;j<20+rnd.nextInt(80)&&t.length()<14000;j++)
    t.append(words[rnd.nextInt(words.length)]).append(switch(rnd.nextInt(5)){case 0->"\r\n";case 1->"\t";case 2->" ";case 3->"\u00a0";default->"   ";});
   verify(t.toString());
  }
  System.out.println("QWEN CHUNK POLICY PASS: "+checks+" assertions");
 }
}
