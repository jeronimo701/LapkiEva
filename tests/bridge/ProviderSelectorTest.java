package ru.nanospora.fairykeyboard;
public final class ProviderSelectorTest {
 static int n;
 static void eq(Object a,Object b){++n;if(!java.util.Objects.equals(a,b))throw new AssertionError(a+" != "+b);}
 public static void main(String[] args){
  var t=TranslatorBridgePolicy.Provider.TRANSLATOR;var b=TranslatorBridgePolicy.Provider.BAG;
  eq(TranslatorBridgePolicy.provider(null),t);eq(TranslatorBridgePolicy.provider(""),t);
  eq(TranslatorBridgePolicy.provider("garbage"),t);eq(TranslatorBridgePolicy.provider("translator"),t);eq(TranslatorBridgePolicy.provider("bag"),b);
  eq(t.pkg,"ru.nanospora.evatranslator");eq(b.pkg,"ru.nanospora.evabag");
  eq(b.permission,"ru.nanospora.evabag.permission.TRANSLATE");eq(b.authority,"ru.nanospora.evabag.provider");
  for(var selected:TranslatorBridgePolicy.Provider.values())
   for(String pkg:new String[]{t.pkg,b.pkg,"ru.nanospora.evabag.translatepreview","other",null})
    for(String auth:new String[]{t.authority,b.authority,"ru.nanospora.evabag.translatepreview.provider","other",null})
     for(boolean exp:new boolean[]{false,true})for(boolean signer:new boolean[]{false,true})
      for(boolean pin:new boolean[]{false,true})for(boolean perm:new boolean[]{false,true})
       eq(TranslatorBridgePolicy.trusted(selected,pkg,auth,exp,signer,pin,perm),
          selected.pkg.equals(pkg)&&selected.authority.equals(auth)&&exp&&signer&&pin&&perm);
  System.out.println("PROVIDER_SELECTOR PASS "+n+" assertions");
 }
}
