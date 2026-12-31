package ru.nanospora.fairykeyboard;
import java.util.List;
import java.util.Random;
public class MlKitTranslationPlanTest {
 private static int n;
 static void ok(boolean value,String detail){n++;if(!value)throw new AssertionError(detail+" #"+n);}
 static long calls(List<LlmEditChunks.Part> p){return p.stream().filter(LlmEditChunks.Part::process).count();}
 static List<LlmEditChunks.Part> roundtrip(String text,boolean split){
  var parts=MlKitTranslationPlan.plan(text,split);
  ok(parts!=null,"plan");
  StringBuilder raw=new StringBuilder();
  var assembly=new LlmEditChunks.Assembly(text,parts);
  for(var p:parts){raw.append(p.original());assembly.append(p,p.process()?p.core():null);}
  ok(raw.toString().equals(text),"lossless partition");
  ok(assembly.finish().text().equals(text),"lossless assembly");
  return parts;
 }
 public static void main(String[] args){
  String ru="Привет, это длинный рассказ. ".repeat(55).strip(), en="Hello, this is a long story. ".repeat(55).strip();
  ok(ru.length()>540,"long input");
  ok(calls(roundtrip(ru,true))>1,"split legacy");
  ok(calls(roundtrip(ru,false))==1,"whole one call");
  ok(MlKitTranslationPlan.validate(ru,en,"RU_TO_EN",false).equals(en),"whole valid");
  ok(MlKitTranslationPlan.validate(en,ru,"EN_TO_RU",false).equals(ru),"whole reverse valid");
  ok(MlKitTranslationPlan.validate(ru,en,"RU_TO_EN",true)==null,"legacy still bounded");
  ok(LlmEditPolicy.validate(ru,en,"RU_TO_EN")==null,"Qwen still bounded");
  String paragraphs="  "+ru+"\r\n\r\n  "+ru+"\n\n\t"+ru+"  ";
  var p=roundtrip(paragraphs,false);
  ok(calls(p)==1,"all paragraphs one call");
  String core=p.get(0).core();
  String result=MlKitTranslationPlan.validate(core,en+"\n\n"+en+"\r\n\r\n"+en,"RU_TO_EN",false);
  ok(result.equals(en+"\r\n\r\n  "+en+"\n\n\t"+en),"original separators restored");
  ok(MlKitTranslationPlan.validate(core,en+" "+en+" "+en,"RU_TO_EN",false)==null,"lost boundaries reject");
  ok(MlKitTranslationPlan.validate(core,en+"\n\n"+en+"\n\n"+en+"\n\n"+en,"RU_TO_EN",false)==null,"added boundaries reject");
  String code="  "+ru+"\n\n`x=12`\n\n"+ru+"\n\n"+ru+"\n```java\nint x=42;\n```";
  var mixed=roundtrip(code,false);
  ok(calls(mixed)==2,"only code boundaries split");
  ok(mixed.stream().anyMatch(x->!x.process()&&x.core().equals("`x=12`")),"inline code retained");
  ok(mixed.stream().anyMatch(x->!x.process()&&x.core().contains("int x=42;")),"fenced code retained");
  var unclosed=roundtrip(ru+" `unclosed code\n"+ru,false);
  ok(calls(unclosed)==1,"unclosed code protected");
  ok(MlKitTranslationPlan.validate(ru+" https://example.org/a 42",en+" https://example.org/a 42","RU_TO_EN",false)!=null,"URL and number retained");
  ok(MlKitTranslationPlan.validate(ru+" https://example.org/a 42",en+" https://example.org/b 43","RU_TO_EN",false)==null,"changed URL/number reject");
  ok(MlKitTranslationPlan.validate(ru+" сегодня",en+" tomorrow","RU_TO_EN",false)==null,"time marker reject");
  ok(MlKitTranslationPlan.validate(ru,en+" `inserted`","RU_TO_EN",false)==null,"new code reject");
  ok(MlKitTranslationPlan.validate(ru,en+"\uD800","RU_TO_EN",false)==null,"unpaired surrogate reject");
  ok(MlKitTranslationPlan.plan(ru+"\uD800",false)==null,"malformed input reject");
  ok(MlKitTranslationPlan.plan(ru+"\u0001",false)==null,"unsafe input reject");
  ok(MlKitTranslationPlan.plan("я".repeat(16001),false)==null,"our limit");
  ok(calls(roundtrip("я".repeat(16000),false))==1,"no silent length split");
  ok(MlKitTranslationPlan.plan(("текст `код` ").repeat(65),false)==null,"call bound");
  ok(MlKitTranslationPlan.validate(ru,en,"GRAMMAR",false)==null,"no styles in whole mode");
  for(int i=0;i<100;i++){
   String x=ru.substring(0,1+i)+"\n\n"+ru+" `code` "+ru.substring(0,1+i);
   ok(roundtrip(x,true).equals(LlmEditChunks.split(x)),"split compatibility");
   ok(calls(roundtrip(x,false))==2,"whole safe prose regions");
  }
  System.out.println(n+" MLKit plan + validation checks PASS");
 }
}
