package ru.nanospora.fairykeyboard;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.regex.Pattern;
public class MlKitBenchmarkPlanTest {
 public static void main(String[] args)throws Exception {
  var src=Files.readString(Path.of(args[0]));
  var shortMatch=Pattern.compile("const val SHORT = \"([^\"]+)\"").matcher(src);
  if(!shortMatch.find())throw new AssertionError("short fixture");
  var longMatch=Pattern.compile("val LONG = \"\"\"(.*?)\"\"\".trimIndent\\(\\)",Pattern.DOTALL).matcher(src);
  if(!longMatch.find())throw new AssertionError("long fixture");
  var longSample=longMatch.group(1).stripIndent().strip();
  String[] samples={shortMatch.group(1),longSample};
  for(String s:samples){
   if(s.isBlank())throw new AssertionError();
   var a=MlKitTranslationPlan.plan(s,true); var b=MlKitTranslationPlan.plan(s,false);
   if(a==null||b==null)throw new AssertionError("plan unexpectedly rejected");
   long n=a.stream().filter(LlmEditChunks.Part::process).count(),m=b.stream().filter(LlmEditChunks.Part::process).count();
   if(m!=1 || (s.length()>540?n<=1:n!=1))throw new AssertionError("unexpected call count");
   for(var parts:java.util.List.of(a,b)) {var assemble=new LlmEditChunks.Assembly(s,parts);for(var part:parts)assemble.append(part,part.process()?part.core():null);if(!assemble.finish().text().equals(s))throw new AssertionError("roundtrip");}
   System.out.println("BENCHMARK FIXTURE chars="+s.length()+" split_calls="+n+" whole_calls="+m+" exact-roundtrip PASS (no model inference)");
  }
 }
}