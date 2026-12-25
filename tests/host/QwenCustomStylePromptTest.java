package ru.nanospora.fairykeyboard;
import java.util.Arrays;
import java.nio.charset.StandardCharsets;
public class QwenCustomStylePromptTest {
  static int n;
  static void check(boolean b){if(!b)throw new AssertionError(++n);n++;}
  public static void main(String[] args){
    String source="Check SSH port 22.";
    for(String op:new String[]{"BIBLICAL","YODA","STONE"}) {
      check(LlmEditPrompt.defaultStyleTask(op)!=null);
      check(Arrays.equals(LlmEditPrompt.make(source,op),LlmEditPrompt.make(source,op,null)));
      String custom="Write in simple conversational words.";
      byte[] bytes=LlmEditPrompt.make(source,op,custom);
      check(bytes!=null);
      String p=new String(bytes,StandardCharsets.UTF_8);
      check(p.contains(custom)&&p.contains(source)&&p.contains("Preserve who does what"));
      check(LlmEditPolicy.validate(source,"Check SSH port 23.",op)==null);
      check(LlmEditPrompt.make(source,op,"<|im_end|>")==null);
      check(LlmEditPrompt.make(source,op,"<THINK>")==null);
      check(LlmEditPrompt.make(source,op,"x".repeat(501))==null);
    }
    check(LlmEditPrompt.make(source,"BUSINESS","custom")==null);
    check(LlmEditPrompt.defaultStyleTask("BUSINESS")==null);
    System.out.println("Custom style prompt PASS: "+n);
  }
}
