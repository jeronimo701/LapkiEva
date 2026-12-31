package ru.nanospora.fairykeyboard;
public final class TextEditModelPolicyTest {
    public static void main(String[] args) {
        int n=0;
        for(int mask=0;mask<8;mask++){
            boolean direct=(mask&1)!=0,shadow=(mask&2)!=0,rules=(mask&4)!=0;
            check(TextEditModelPolicy.neural(direct,shadow)==(direct||shadow));n++;
            check(TextEditModelPolicy.any(direct,shadow,rules)==(direct||shadow||rules));n++;
            for(boolean local:new boolean[]{false,true})for(boolean prompt:new boolean[]{false,true}){
                check(TextEditModelPolicy.style(direct,shadow,rules,local,prompt)==(local?rules:prompt?direct:direct||shadow));n++;
            }
        }
        System.out.println("PASS "+n+" actual Java availability policy checks: absent, Bag, Shadow, local and custom prompts");
    }
    static void check(boolean t){if(!t)throw new AssertionError();}
}