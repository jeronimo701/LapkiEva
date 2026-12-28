// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Local plain-text dictionary. Only dictation delivery may call apply(), never command routing. */
final class DictationDictionary {
    static final int MAX_BYTES=64*1024;
    private static final int MAX_ALIASES=500;
    private static final String WORD="[\\p{L}\\p{M}\\p{N}]";
    record Rule(List<String> aliases,String target,boolean sensitive) {
        Rule { aliases=List.copyOf(aliases); }
    }
    static final String HEADER="# lapki-dictation-v2";
    private static final Pattern LITERAL_MARKER=Pattern.compile(" (\\\\*)\\[Aa\\]$");
    private final List<Rule> rules;
    private final boolean v2;

    private DictationDictionary(Collection<Rule> rules,boolean v2) { this.rules=List.copyOf(rules); this.v2=v2; }

    static DictationDictionary parse(String input) {
        if(input.length()>MAX_BYTES||input.getBytes(StandardCharsets.UTF_8).length>MAX_BYTES)
            throw new IllegalArgumentException("Словарь больше 64 КБ.");
        if(input.startsWith("\uFEFF"))input=input.substring(1);
        ArrayList<Rule> rules=new ArrayList<>();
        Map<String,Integer> seen=new LinkedHashMap<>();
        String[] lines=input.split("\\r\\n|\\r|\\n",-1);
        boolean v2=lines.length>0&&lines[0].trim().equals(HEADER);
        for(int i=0;i<lines.length;i++) {
            String line=lines[i].trim();
            if(line.isEmpty()||line.startsWith("#"))continue;
            int arrow=line.indexOf(" → ");
            int equals=line.indexOf('=');
            int separator=arrow>=0&&(equals<0||arrow<equals)?arrow:-1;
            int separatorLength=separator<0?1:3;
            if(separator<0)separator=equals;
            if(separator<=0)throw invalid(i,"ожидается «вариант = замена».");
            String target=line.substring(separator+separatorLength).trim();
            boolean sensitive=false;
            if(v2){
                if(target.endsWith(" [Aa]")){sensitive=true;target=target.substring(0,target.length()-5).stripTrailing();}
                else if(target.equals("[Aa]")){sensitive=true;target="";}
                Matcher escaped=LITERAL_MARKER.matcher(target);
                if(escaped.find()&&!escaped.group(1).isEmpty())target=target.substring(0,escaped.start()+1)+target.substring(escaped.start()+2);
                else if(target.matches("\\\\+\\[Aa\\]"))target=target.substring(1);
            }
            if(!safe(target)||target.length()>512)throw invalid(i,"недопустимая или слишком длинная замена.");
            ArrayList<String> aliases=new ArrayList<>();
            for(String raw:line.substring(0,separator).split(",",-1)) {
                String alias=raw.trim();
                if(alias.isEmpty()||alias.length()>160||!safe(alias))
                    throw invalid(i,"пустой, недопустимый или слишком длинный вариант.");
                Integer earlier=seen.putIfAbsent(key(alias),i+1);
                if(earlier!=null)throw invalid(i,"вариант уже есть в строке "+earlier+".");
                if(seen.size()>MAX_ALIASES)throw invalid(i,"допустимо до "+MAX_ALIASES+" вариантов.");
                aliases.add(alias);
            }
            rules.add(new Rule(aliases,target,sensitive));
        }
        DictationDictionary result=new DictationDictionary(rules,v2);
        if(result.text().getBytes(StandardCharsets.UTF_8).length>MAX_BYTES)
            throw new IllegalArgumentException("Словарь после форматирования больше 64 КБ.");
        return result;
    }
    private static boolean safe(String value) {
        return value.codePoints().noneMatch(n->Character.isISOControl(n)&&n!='\t');
    }
    private static IllegalArgumentException invalid(int i,String reason) {
        return new IllegalArgumentException("Строка "+(i+1)+": "+reason);
    }
    private static String key(String alias) { return alias.toLowerCase(Locale.ROOT); }
    boolean containsAlias(String term) {
        String wanted=key(term);
        return rules.stream().flatMap(rule->rule.aliases.stream()).anyMatch(alias->key(alias).equals(wanted));
    }
    int count() { return rules.size(); }
    int aliases() { return rules.stream().mapToInt(rule->rule.aliases.size()).sum(); }
    String text() {
        StringBuilder text=new StringBuilder();
        if(v2)text.append(HEADER).append('\n');
        for(Rule rule:rules){
            text.append(String.join(", ",rule.aliases)).append(" = ").append(v2?escapedTarget(rule.target):rule.target);
            if(v2&&rule.sensitive)text.append(" [Aa]");
            text.append('\n');
        }
        return text.toString();
    }
    private static String escapedTarget(String target){
        Matcher escaped=LITERAL_MARKER.matcher(target);
        if(escaped.find())return target.substring(0,escaped.start()+1)+"\\"+target.substring(escaped.start()+1);
        if(target.matches("\\\\*\\[Aa\\]"))return "\\"+target;
        return target;
    }
    static String editorText(String old){
        DictationDictionary d=parse(old);
        return d.v2?old:new DictationDictionary(d.rules,true).text();
    }
    static String literalTarget(String target){return escapedTarget(target);}
    DictationDictionary merge(DictationDictionary incoming) {
        Set<String> replacements=new java.util.HashSet<>();
        for(Rule rule:incoming.rules)for(String alias:rule.aliases)replacements.add(key(alias));
        List<Rule> merged=new ArrayList<>();
        for(Rule rule:rules) {
            List<String> remaining=new ArrayList<>();
            for(String alias:rule.aliases)if(!replacements.contains(key(alias)))remaining.add(alias);
            if(!remaining.isEmpty())merged.add(new Rule(remaining,rule.target,rule.sensitive));
        }
        merged.addAll(incoming.rules);
        return parse(new DictationDictionary(merged,v2||incoming.v2).text());
    }
    private record Match(int end,String replacement) {}
    String apply(String source) {
        // Match only the original, prefer the longest match at a given position, and never cascade.
        TreeMap<Integer,Match> matches=new TreeMap<>();
        for(Rule rule:rules)for(String alias:rule.aliases) {
            Pattern pattern=Pattern.compile("(?<!"+WORD+")"+Pattern.quote(alias)+"(?!"+WORD+")",
                rule.sensitive?0:Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
            Matcher matcher=pattern.matcher(source);
            while(matcher.find()) {
                int start=matcher.start(),end=matcher.end();
                Match old=matches.get(start);
                if(old==null||old.end()<end)matches.put(start,new Match(end,decode(rule.target)));
            }
        }
        if(matches.isEmpty())return source;
        StringBuilder result=new StringBuilder();
        int at=0;
        for(var entry:matches.entrySet()) {
            int start=entry.getKey();
            Match match=entry.getValue();
            if(start<at)continue;
            result.append(source,at,start);
            at=match.end();
            if(match.replacement().isEmpty())at=repairAdjacentPunctuation(source,at,result);
            else result.append(match.replacement());
        }
        return result.append(source,at,source.length()).toString();
    }
    // Repair just the gap made by deleting a spoken filler. Never sweep punctuation elsewhere.
    private static int repairAdjacentPunctuation(String source,int at,StringBuilder left) {
        int right=at;
        while(right<source.length()&&horizontalSpace(source.charAt(right)))right++;
        if(right==source.length()||".,!?;:…".indexOf(source.charAt(right))<0)return at;
        int previous=left.length();
        while(previous>0&&horizontalSpace(left.charAt(previous-1)))previous--;
        boolean atLineStart=previous==0||left.charAt(previous-1)=='\n'||left.charAt(previous-1)=='\r';
        char punctuation=source.charAt(right);
        if(atLineStart&&punctuation==',') {
            int after=right+1;
            while(after<source.length()&&horizontalSpace(source.charAt(after)))after++;
            return after; // Keep existing indentation, not the comma or its following spaces.
        }
        if(!atLineStart)left.setLength(previous);
        if(punctuation==','&&previous>0&&left.charAt(previous-1)==',') {
            int after=right+1;
            if(after<source.length()&&!horizontalSpace(source.charAt(after))&&
               Character.isLetterOrDigit(source.codePointAt(after)))left.append(' ');
            return after; // Keep the already existing comma, not the duplicate.
        }
        return right; // Preserve a real sentence mark without a space before it.
    }
    private static boolean horizontalSpace(char c) {
        return c==' '||c=='\t'||c=='\u00A0'||c=='\u202F';
    }
    private static String decode(String target) {
        if(!target.matches("(?:\\\\[nt])+"))return target;
        return target.replace("\\n","\n").replace("\\t","\t");
    }
}
