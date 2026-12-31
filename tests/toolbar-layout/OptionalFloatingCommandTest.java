package ru.govorun.keyboard;
import android.content.SharedPreferences;
import java.lang.reflect.Proxy;
import java.util.*;
import ru.govorun.keyboard.ui.KeyboardToolbarItem;
public final class OptionalFloatingCommandTest {
    static int count=0;
    static void check(boolean c,String msg){count++;if(!c)throw new AssertionError(msg);}
    static final KeyboardCommand F=KeyboardCommand.FLOATING_KEYS;
    static SharedPreferences prefs(Map<String,Object> map){
        return (SharedPreferences)Proxy.newProxyInstance(SharedPreferences.class.getClassLoader(),new Class<?>[]{SharedPreferences.class},(ob,m,args)->{
            switch(m.getName()){
                case "contains": return map.containsKey(args[0]);
                case "getString": case "getStringSet": return map.getOrDefault(args[0],args[1]);
                case "edit": return Proxy.newProxyInstance(SharedPreferences.Editor.class.getClassLoader(),new Class<?>[]{SharedPreferences.Editor.class},(e,em,a)->{
                    switch(em.getName()){
                        case "putString": case "putStringSet": map.put((String)a[0],a[1]);return e;
                        case "remove": map.remove(a[0]);return e;
                        case "apply": return null;
                        case "commit": return true;
                        default:throw new UnsupportedOperationException(em.getName());
                    }
                });
                default:throw new UnsupportedOperationException(m.getName());
            }
        });
    }
    static KeyboardCommandLayout read(SharedPreferences p,boolean own){return KeyboardCommandLayout.Companion.read(p,own,own);}
    static void write(SharedPreferences p,boolean own,KeyboardCommandLayout x){x.write(p.edit(),own).apply();}
    public static void main(String[] args){
        // Exercising real compiled Kotlin production layout and enum using an in-memory prefs interface.
        Map<String,Object> map=new HashMap<>();
        SharedPreferences p=prefs(map);
        check(!read(p,false).getVisible().contains(F),"fresh hidden");
        check(read(p,false).getCommands().contains(F),"fresh available");
        check(!read(p,true).getVisible().contains(F),"fresh own hidden");
        map.put("keyboard_command_order","COPY,CLIPBOARD,SETTINGS,IMPROVE");
        map.put("keyboard_commands_hidden",Set.of("SETTINGS"));
        var legacy=read(p,false);
        check(!legacy.getVisible().contains(F),"legacy hidden");
        check(legacy.getVisible().get(0)==KeyboardCommand.COPY,"legacy order");
        check(!legacy.getVisible().contains(KeyboardCommand.SETTINGS),"legacy hidden setting");
        KeyboardCommandLayout.Companion.splitLegacyLayout(p);
        check(!read(p,true).getVisible().contains(F),"migrated own hidden");
        write(p,false,legacy.show(F));
        var added=read(p,false);
        check(added.getVisible().contains(F),"add persists");
        check(added.getVisible().get(added.getVisible().size()-1)==F,"added at end");
        check(!read(p,true).getVisible().contains(F),"own scoped");
        check(added.getVisible().stream().filter(c->c==F).count()==1,"one button");
        check(added.show(F).getVisible().stream().filter(c->c==F).count()==1,"idempotent add");
        var items=added.items(List.of(),true,false);
        int from=-1;for(int i=0;i<items.size();i++)if(items.get(i).getKey().equals(F.name()))from=i;
        check(from>=0,"render item");
        write(p,false,added.move(items,from,0));
        check(read(p,false).getVisible().get(0)==F,"reorder persists");
        write(p,true,read(p,true).show(F));
        check(read(p,true).getVisible().contains(F),"own add persists");
        write(p,false,read(p,false).hide(F));
        check(!read(p,false).getVisible().contains(F),"remove persists");
        check(read(p,true).getVisible().contains(F),"own untouched");
        KeyboardCommandLayout.Companion.reset(p.edit(),false);
        check(!read(p,false).getVisible().contains(F),"reset hidden");
        KeyboardCommandLayout.Companion.reset(p.edit(),true);
        check(!read(p,true).getVisible().contains(F),"own reset hidden");
        check(F.getIcon()==R.drawable.ic_keyboard_float,"same icon");
        System.out.println("PASS "+count+" actual compiled Kotlin command layout checks (host SharedPreferences proxy)");
    }
}