package ru.nanospora.fairykeyboard;
import java.nio.charset.StandardCharsets;
public final class LlmStylePolicyTest {
 static int n;static void ok(boolean v){n++;if(!v)throw new AssertionError("style "+n);}
 static boolean accept(String a,String b,String op){return LlmEditPolicy.validate(a,b,op)!=null;}
 static String prompt(String a,String op){return new String(LlmEditPrompt.make(a,op),StandardCharsets.UTF_8);}
 public static void main(String[] args){
  String a="Вчера решил проверить SSH. 192.168.1.148, порт 22. Нужен API, 10 ГБ.";
  String b="Вчера проверка SSH: 192.168.1.148:22. Нужен API, 10 ГБ.";
  ok(accept(a,b,"SHORT"));ok(!accept(a,b,"GRAMMAR"));
  ok(!accept(a,b.replace("API",""),"SHORT"));
  ok(!accept(a,b.replace("10 ГБ",""),"SHORT"));
  ok(!accept(a,b.replace("22","23"),"SHORT"));
  ok(!accept(a,b.replace("Вчера","Ранее"),"SHORT"));
  ok(!accept(a,"Yesterday SSH IP 192.168.1.148 port 22 API 10 GB.","BUSINESS"));
  ok(accept(a,"Вчера проверка SSH потребовала 10 ГБ. API: 192.168.1.148, порт 22.","BUSINESS")); // reorder same anchors only
  ok(!accept(a,"Вчера проверка SSH потребовала 10 ГБ. API: 192.168.1.148, порт 22.","GRAMMAR"));
  ok(accept("Вчера решил проверить компьютер.","Вчера решил проверить компьютер Windows.","BUSINESS"));
  ok(!accept("Вчера решили проверить компьютер.","Yesterday tested the computer.","FRIENDLY"));
  ok(accept("Вчера решил проверить компьютер.","Yesterday I decided to test the computer.","RU_TO_EN"));
  ok(!accept("Вчера решил проверить компьютер.","Вчера решил проверить компьютер.","RU_TO_EN"));
  String x="Вчера работали.";
  ok(!prompt(x,"BUSINESS").equals(prompt(x,"FRIENDLY")));
  ok(!prompt(x,"BIBLICAL").equals(prompt(x,"STONE")));
  ok(!prompt(x,"STONE").contains("палка взять"));
  ok(!accept("Проверю SSH, порт 22.","И се, путник проверит SSH, порт 22.","BIBLICAL"));
  ok(!accept("Проверю SSH, порт 22.","Плотник SSH проверять. Порт 22.","STONE"));
  ok(!accept("Вчера мы решили проверить компьютер, который тормозит после запуска системы, но иногда работает нормально.","Вчера компьютер чинить.","STONE"));
  ok(prompt(x,"GRAMMAR").contains("Correct spelling, grammar and punctuation without rephrasing unnecessarily."));
  System.out.println("STYLE POLICY PASS: "+n);
 }
}
