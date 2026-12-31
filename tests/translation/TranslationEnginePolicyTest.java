package ru.nanospora.fairykeyboard;
public class TranslationEnginePolicyTest {
    public static void main(String[] args) {
        int checks=0;
        for(String engine:new String[]{"qwen","mlkit",null,"bad"}) {
            boolean google="mlkit".equals(engine);
            if(!TranslationEnginePolicy.engine(engine).equals(google?"mlkit":"qwen"))throw new AssertionError("default"); checks++;
            for(String style:new String[]{null,"GRAMMAR","CUSTOM","RU_TO_EN","EN_TO_RU","BIBLICAL"}) {
                boolean translation="RU_TO_EN".equals(style)||"EN_TO_RU".equals(style);
                if(TranslationEnginePolicy.google(engine,style)!=(google&&translation))throw new AssertionError("route"); checks++;
                for(int n=0;n<8;n++) {
                    boolean q=(n&1)!=0,g=(n&2)!=0,r=(n&4)!=0;
                    boolean expected="CUSTOM".equals(style)?r:google&&translation?g:q;
                    if(TranslationEnginePolicy.available(engine,style,q,g,r)!=expected)throw new AssertionError("specific readiness");checks++;
                    if(TranslationEnginePolicy.any(engine,q,g,r)!=(q||r||google&&g))throw new AssertionError("menu availability"); checks++;
                }
            }
        }
        System.out.println(checks+" route/readiness assertions PASS");
    }
}
