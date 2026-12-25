import ru.govorun.keyboard.editor.AccidentalShiftPolicy;
import ru.govorun.keyboard.editor.SelectionWrapPolicy;
import java.util.Random;

public final class ShiftWrapPolicyTest {
    private static int checks;
    static void check(boolean v, String message) { checks++; if (!v) throw new AssertionError(message); }
    static void eq(Object a,Object b,String message) {check(java.util.Objects.equals(a,b),message);}
    static void testShift() {
        String typo = "\u043f\u0440\u041c\u043e", lower="\u043f\u0440\u043c\u043e";
        eq(AccidentalShiftPolicy.normalize(typo,2,true,false),lower,"manual isolated cyrillic");
        eq(AccidentalShiftPolicy.normalize(typo,2,false,false),typo,"OFF unchanged");
        eq(AccidentalShiftPolicy.normalize(typo,2,true,true),typo,"explicit dictionary protected");
        eq(AccidentalShiftPolicy.normalize(typo,-1,true,false),typo,"no shift evidence");
        eq(AccidentalShiftPolicy.normalize(typo,-2,true,false),typo,"multiple shifts");
        String title = "\u041f\u0440\u041c\u043e", titleFixed = "\u041f\u0440\u043c\u043e";
        eq(AccidentalShiftPolicy.normalize(title,2,true,false,true),titleFixed,"verified initial auto caps");
        eq(AccidentalShiftPolicy.normalize(title,2,true,false,false),title,"manual initial remains");
        eq(AccidentalShiftPolicy.normalize(title,2,false,false,true),title,"OFF initial remains");
        eq(AccidentalShiftPolicy.normalize(title,2,true,true,true),title,"exact spelling wins");
        check(!AccidentalShiftPolicy.ordinaryContext("\u0060\u0060\u0060\ncode ",true),"open fence");

        for (String text : new String[]{"SSH","GitHub","iPhone","fooBar","HTTP","HTTPs","AbCd","aBCd",
                "\u041f\u0440\u041c\u043e","\u043f\u0440\u041c\u041e","\u043f\u0420\u043c\u043e","\u043f\u0440\u043c\u041e",
                "\u043f\u0440\u041c0","\u043f\u0440\u041c\u043e-1","\u043f\u0440\u041c\u043e.com","ab\u041co",
                "\u043f\u0440\u041c\u043e@example.com"}) {
            for(int i=-2;i<=text.length();i++) eq(AccidentalShiftPolicy.normalize(text,i,true,false),text,"non eligible");
        }
        String alph="\u0430\u0431\u0432\u0433\u0434\u0435\u0451\u0436\u0437\u0438\u0439\u043a\u043b\u043c\u043d\u043e\u043f\u0440\u0441\u0442\u0443\u0444\u0445\u0446\u0447\u0448\u0449\u044a\u044b\u044c\u044d\u044e\u044f";
        Random rng=new Random(20261225);
        for(int k=0;k<5000;k++){
            int n=4+rng.nextInt(61), i=2+rng.nextInt(n-3);
            StringBuilder s=new StringBuilder();for(int j=0;j<n;j++)s.append(alph.charAt(rng.nextInt(alph.length())));
            String word=s.toString();
            s.setCharAt(i,Character.toUpperCase(s.charAt(i)));
            String raw=s.toString();
            eq(AccidentalShiftPolicy.normalize(raw,i,true,false),word,"normalization property");
            eq(AccidentalShiftPolicy.normalize(raw,i,false,false),raw,"off property");
            eq(AccidentalShiftPolicy.normalize(raw,i,true,true),raw,"protected property");
            eq(AccidentalShiftPolicy.normalize(raw,i-1,true,false),raw,"wrong evidence");
        }
        check(AccidentalShiftPolicy.ordinaryContext("",true),"start");
        check(!AccidentalShiftPolicy.ordinaryContext("",false),"truncated start");
        check(AccidentalShiftPolicy.ordinaryContext("hello ",false),"space");
        check(AccidentalShiftPolicy.ordinaryContext("hello (",false),"paren");
        for(String s:new String[]{"https://example.com/","http://a ","a@b ","x = ","foo:: ","C:\\\\ ","{ ","} ","< ","> ","x_", "abc.", "abc/", "\u0060code ", "path\\\\dir "})
            check(!AccidentalShiftPolicy.ordinaryContext(s,true),"technical context");
    }
    static void testWrap(){
        String emoji="\ud83d\udc69\u200d\ud83d\udcbb";
        String original="abc \u043f\u0440\u0438\u0432\u0435\u0442\n  "+emoji+"\r\n\u0065\u0301  ";
        eq(SelectionWrapPolicy.wrapped("\u00ab",original,"\u00bb"),"\u00ab"+original+"\u00bb","preserve exact");
        String fence="\u0060\u0060\u0060";
        eq(SelectionWrapPolicy.wrapped(fence+"\n",original,"\n"+fence),fence+"\n"+original+"\n"+fence,"multiline code");
        check(SelectionWrapPolicy.sameRange(10,15,15,10),"reverse selection");
        check(!SelectionWrapPolicy.sameRange(10,15,10,14),"stale");
        check(!SelectionWrapPolicy.sameRange(10,10,10,10),"collapsed");
        check(!SelectionWrapPolicy.sameRange(-1,3,-1,3),"unknown");
        check(SelectionWrapPolicy.validSelection(30,30+original.length(),original),"utf16");
        check(SelectionWrapPolicy.validSelection(30+original.length(),30,original),"utf16 reverse");
        check(!SelectionWrapPolicy.validSelection(30,31,original),"mismatched length");
        check(!SelectionWrapPolicy.validSelection(0,1,"\ud800"),"split surrogate high");
        check(!SelectionWrapPolicy.validSelection(0,1,"\udc00"),"split surrogate low");
        check(!SelectionWrapPolicy.validPair("",""),"empty pair");
        check(SelectionWrapPolicy.validPair("","!"),"suffix only");
        check(SelectionWrapPolicy.validPair(emoji,""),"emoji");
        check(SelectionWrapPolicy.validPair("\n\t","x"),"newline and tab");
        check(!SelectionWrapPolicy.validPair("\u0000","x"),"NUL rejected");
        check(!SelectionWrapPolicy.validPair("\ud800","x"),"unpaired");
        check(!SelectionWrapPolicy.validPair("x".repeat(65),"y"),"too long");
        check(SelectionWrapPolicy.validPair("x".repeat(64),"y"),"max length");
        check(SelectionWrapPolicy.wrapped("(",")".repeat(16001),")")==null,"bounded selection");
        Random rng=new Random(7);
        String[] seq={"A","я","\r","\n"," ","\t",emoji,"\u0060","\u0301"};
        for(int k=0;k<2000;k++){
            StringBuilder sb=new StringBuilder();int n=1+rng.nextInt(60);
            for(int j=0;j<n;j++)sb.append(seq[rng.nextInt(seq.length)]);
            String s=sb.toString(),p="prefix "+emoji+"\n",suffix="\n"+emoji;
            String w=SelectionWrapPolicy.wrapped(p,s,suffix);
            eq(w.substring(p.length(),w.length()-suffix.length()),s,"content preservation");
            int start=1+rng.nextInt(1000);
            check(SelectionWrapPolicy.validSelection(start,start+s.length(),s),"valid");
            check(!SelectionWrapPolicy.validSelection(start,start+s.length()+1,s),"stale length");
        }
    }
    public static void main(String[] args){testShift();testWrap();System.out.println("PASS "+checks+" checks");}
}

