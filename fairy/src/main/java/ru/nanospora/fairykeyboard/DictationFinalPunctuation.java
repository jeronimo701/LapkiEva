// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;

import java.util.ArrayDeque;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Conservative, deterministic correction of a fully assembled Russian ASR result. */
final class DictationFinalPunctuation {
    private DictationFinalPunctuation() {}
    private static final String LETTER = "\\p{IsCyrillic}";
    private static final String WORD_END = "[\\p{IsCyrillic}»”\\)\\]]";
    // Do not interpret code, paths, commands, handles, versions, addresses, decimals,
    // timestamps or mixed/language input as prose. Leave those segments as emitted.
    private static final Pattern TECH = Pattern.compile(
        "[\\p{IsLatin}@/\\\\_#={}<>%]|\\x60|\\p{N}[.,:/\\-–—]\\p{N}|[\\p{N}]\\s*\"|[\\p{N}]\\s*'|\\p{Cntrl}|\\p{Zl}|\\p{Zp}|(?<!\\p{L})\\p{IsCyrillic}—\\p{IsCyrillic}(?!\\p{L})");
    private static final Pattern RUSSIAN = Pattern.compile(LETTER);
    private static final Pattern DUP = Pattern.compile("(?<="+WORD_END+")([,;])\\1+(?= *"+LETTER+"|$)");
    private static final Pattern BEFORE = Pattern.compile("(?<="+WORD_END+") +(?=[,;:!?])");
    private static final Pattern AFTER = Pattern.compile("(?<="+WORD_END+")([,;:])(?="+LETTER+")");
    private static final Pattern DOT = Pattern.compile("(?<!"+LETTER+")("+LETTER+"{2,})\\.(?=[А-ЯЁ][а-яё])");
    private static final Set<String> ABBR = Set.of("ул","им","рис","ст","стр","см","пр","др","гл","пос","обл","гр","проф","доц","руб","коп","мин","сек","чел","кв","тел");
    private static final Pattern DASH_LEFT = Pattern.compile("(?<="+LETTER+")—(?= *"+LETTER+")");
    private static final Pattern DASH_RIGHT = Pattern.compile("("+LETTER+" *)—(?="+LETTER+")");
    private static final Pattern SPEECH = Pattern.compile(
        "(?iu)(?:^|[^\\p{L}])(?:сказал(?:а|и)?|говорю|говорит|говорил(?:а|и)?|думаю|думал(?:а|и)?|подумал(?:а|и)?|ответил(?:а|и)?|спросил(?:а|и)?|написал(?:а|и)?|крикнул(?:а|и)?|цитирую|произн[её]с(?:ла|ли)?|прошептал(?:а|и)?|воскликнул(?:а|и)?)\\s*[:,]?\\s*$");
    private static boolean blank(String text){return text.codePoints().allMatch(cp->Character.isWhitespace(cp)||Character.isSpaceChar(cp));}
    private static String trimTrailing(String text){int end=text.length();while(end>0&&(Character.isWhitespace(text.charAt(end-1))||Character.isSpaceChar(text.charAt(end-1))))end--;return text.substring(0,end);}
    private static String trimLeading(String text){int start=0;while(start<text.length()&&(Character.isWhitespace(text.charAt(start))||Character.isSpaceChar(text.charAt(start))))start++;return text.substring(start);}
    private static boolean prose(String s) {
        return RUSSIAN.matcher(s).find() && !TECH.matcher(s).find();
    }
    /** True only for new/complete prose, never a selected range or the middle of a field.
        The caller separately rejects selections; a preceding unfinished sentence is continuation. */
    static boolean standalone(String left,String right) {
        if (!blank(right)) return false;
        String l=trimTrailing(left);
        if(l.isEmpty())return true;
        while(!l.isEmpty()&&"»”\")]".indexOf(l.charAt(l.length()-1))>=0)
            l=trimTrailing(l.substring(0,l.length()-1));
        return !l.isEmpty()&&".?!…".indexOf(l.charAt(l.length()-1))>=0&&prose(lastToken(l));
    }
    /** Only true inter-chunk seams can collapse one identical separator. Raw recovery remains separate.
        No terminal punctuation is synthesized while composing partial recognizer results. */
    static String compose(List<String> parts,boolean correct) {
        StringBuilder all=new StringBuilder();
        for(String input:parts) {
            String part=input.trim();
            if(part.isEmpty())continue;
            if(all.length()>0) {
                char mark=all.charAt(all.length()-1);
                if(correct && ",;.!?".indexOf(mark)>=0 && part.charAt(0)==mark
                        && all.length()>1 && part.length()>1
                        && Character.UnicodeScript.of(all.charAt(all.length()-2))==Character.UnicodeScript.CYRILLIC
                        && ",;.!?…".indexOf(part.charAt(1))<0
                        && prose(lastToken(all.toString())) && prose(part)) {
                    part=trimLeading(part.substring(1));
                }
                if(!part.isEmpty())all.append(' ');
            }
            all.append(part);
        }
        return all.toString();
    }
    private static String lastToken(String text) {
        int start=text.length();
        while(start>0&&!Character.isWhitespace(text.charAt(start-1)))start--;
        return text.substring(start);
    }
    static String clean(String raw,boolean enabled,boolean wholeResult,boolean finalPeriod) {
        if(!enabled||!wholeResult||!prose(raw))return raw;
        String s=BEFORE.matcher(raw).replaceAll("");
        s=DUP.matcher(s).replaceAll("$1");
        s=AFTER.matcher(s).replaceAll("$1 ");
        Matcher d=DOT.matcher(s);
        StringBuffer dots=new StringBuffer();
        while(d.find()){
            String word=d.group(1);
            d.appendReplacement(dots,Matcher.quoteReplacement(word+"."+ (ABBR.contains(word.toLowerCase(Locale.ROOT))?"":" ")));
        }
        s=d.appendTail(dots).toString();
        s=DASH_LEFT.matcher(s).replaceAll(" —");
        // Require Cyrillic left of the dash (possibly with spaces), not arbitrary punctuation.
        s=DASH_RIGHT.matcher(s).replaceAll("$1— ");
        return closeOne(s,finalPeriod);
    }
    private record Open(char opening,char close,int at) {}
    private static String closeOne(String s,boolean finalPeriod) {
        ArrayDeque<Open> stack=new ArrayDeque<>();
        boolean nested=false;
        for(int i=0;i<s.length();i++){
            char c=s.charAt(i);
            if(c=='"'){
                if(!stack.isEmpty() && stack.peek().close()=='"')stack.pop();
                else {nested|=!stack.isEmpty();stack.push(new Open(c,c,i));}
                continue;
            }
            int opener="«“([".indexOf(c);
            if(opener>=0){nested|=!stack.isEmpty();stack.push(new Open(c,"»”)]".charAt(opener),i));continue;}
            if("»”)]".indexOf(c)>=0){
                if(stack.isEmpty()||stack.peek().close()!=c)return s;
                stack.pop();
            }
        }
        if(nested||stack.size()!=1)return s;
        Open open=stack.pop();
        String before=s.substring(0,open.at());
        String after=s.substring(open.at()+1);
        if(!RUSSIAN.matcher(after).find()||blank(before))return s;
        if(open.opening()=='«'||open.opening()=='"'||open.opening()=='“') {
            if(!SPEECH.matcher(before).find())return s;
        } else {
            if(!RUSSIAN.matcher(before).find()||after.indexOf('«')>=0||after.indexOf('"')>=0
                    ||after.indexOf('(')>=0||after.indexOf('[')>=0)return s;
        }
        int end=s.length();while(end>0&&s.charAt(end-1)==' ')end--;
        if(end<=open.at()+1)return s;
        char tail=s.charAt(end-1);
        if(tail=='.'&&(end<2||s.charAt(end-2)!='.'))
            return s.substring(0,end-1)+open.close()+"."+s.substring(end);
        if("?!…".indexOf(tail)>=0 || (tail=='.'&&end>=2&&s.charAt(end-2)=='.'))
            return s.substring(0,end)+open.close()+s.substring(end);
        if(Character.UnicodeScript.of(tail)!=Character.UnicodeScript.CYRILLIC)return s;
        return s.substring(0,end)+open.close()+(finalPeriod?".":"")+s.substring(end);
    }
}
