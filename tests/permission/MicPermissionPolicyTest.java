package ru.nanospora.fairykeyboard;
public final class MicPermissionPolicyTest {
    static int n;
    static void eq(Object a,Object b) {
        ++n;if(!a.equals(b)) throw new AssertionError(a+" != "+b);
    }
    public static void main(String[] args) {
        var G=LapkiMicPermissionPolicy.Next.GRANTED;
        var R=LapkiMicPermissionPolicy.Next.REQUEST;
        var E=LapkiMicPermissionPolicy.Next.EXPLAIN;
        var S=LapkiMicPermissionPolicy.Next.SETTINGS;
        for(boolean granted:new boolean[]{false,true})
          for(boolean rationale:new boolean[]{false,true})
            for(boolean asked:new boolean[]{false,true}) {
                eq(LapkiMicPermissionPolicy.next(granted,rationale,asked),granted?G:rationale?E:asked?S:R);
                for(boolean present:new boolean[]{false,true}) {
                    eq(LapkiMicPermissionPolicy.afterResult(asked,present,granted),!granted&&(present||asked));
                }
            }
        boolean asked=false;
        eq(LapkiMicPermissionPolicy.next(false,false,asked),R);
        asked=LapkiMicPermissionPolicy.afterResult(asked,true,false);
        eq(LapkiMicPermissionPolicy.next(false,true,asked),E);
        asked=LapkiMicPermissionPolicy.afterResult(asked,true,false);
        eq(LapkiMicPermissionPolicy.next(false,false,asked),S);
        asked=LapkiMicPermissionPolicy.afterResult(asked,true,true);
        eq(LapkiMicPermissionPolicy.next(true,false,asked),G);
        eq(LapkiMicPermissionPolicy.next(false,false,asked),R); // grant revoked, once permission expires
        asked=LapkiMicPermissionPolicy.afterResult(false,false,false);
        eq(LapkiMicPermissionPolicy.next(false,false,asked),R); // interrupted permission dialog
        System.out.println("MIC_PERMISSION_POLICY PASS "+n+" assertions");
    }
}
