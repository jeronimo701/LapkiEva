// SPDX-License-Identifier: GPL-3.0-only
package ru.nanospora.fairykeyboard;
import java.util.List;

public final class DictationFinalPunctuationTest {
    private static int samples, assertions;
    static void eq(String expected,String actual,String label){
        assertions++;
        if(!expected.equals(actual))throw new AssertionError(label+"\nexpected: "+expected+"\nactual: "+actual);
    }
    static void check(boolean value,String label){assertions++;if(!value)throw new AssertionError(label);}
    static void sample(String raw,String expected){
        samples++;
        eq(expected,DictationFinalPunctuation.clean(raw,true,true,true),"sample "+samples);
        eq(expected,DictationFinalPunctuation.clean(expected,true,true,true),"idempotence "+samples);
        eq(raw,DictationFinalPunctuation.clean(raw,false,true,true),"disabled "+samples);
        eq(raw,DictationFinalPunctuation.clean(raw,true,false,true),"continuation "+samples);
    }
    static void unchanged(String... a){for(String s:a)sample(s,s);}
    static void pairs(String[][] a){for(String[] p:a)sample(p[0],p[1]);}
    public static void main(String[] args){
        // 40 paired-quote cases: direct speech only, no invented semantic punctuation.
        pairs(new String[][]{
            {"Я думаю: «Пора домой.","Я думаю: «Пора домой»."},
            {"Он сказал «Привет.","Он сказал «Привет»."},
            {"Она сказала: «Я приду?","Она сказала: «Я приду?»"},
            {"Мы сказали: «Хватит!","Мы сказали: «Хватит!»"},
            {"Я ответил: «Хорошо…","Я ответил: «Хорошо…»"},
            {"Он спросил: «Ты дома?!","Он спросил: «Ты дома?!»"},
            {"Я подумал: «Вот так","Я подумал: «Вот так»."},
            {"Она написала: «Здравствуй.","Она написала: «Здравствуй»."},
            {"Он крикнул: «Беги!","Он крикнул: «Беги!»"},
            {"Я говорю: «Давай.","Я говорю: «Давай»."},
            {"Он говорит: «Так бывает.","Он говорит: «Так бывает»."},
            {"Она подумала: «Хорошая идея.","Она подумала: «Хорошая идея»."},
            {"Я цитирую: «Это точно.","Я цитирую: «Это точно»."},
            {"Он произнёс: «Спасибо.","Он произнёс: «Спасибо»."},
            {"Она прошептала: «Тихо.","Она прошептала: «Тихо»."},
            {"Он воскликнул: «Ура!","Он воскликнул: «Ура!»"},
            {"Я сказал: \"Привет.","Я сказал: \"Привет\"."},
            {"Он ответил \"Почему?","Он ответил \"Почему?\""},
            {"Я говорю: “Хорошо.","Я говорю: “Хорошо”."},
            {"Я думаю: «Ну да...","Я думаю: «Ну да...»"}
        });
        unchanged(
            "Я думаю: «Да».","Он сказал: «Привет!»","Он сказал: \"Привет\".",
            "Прочитал «Книга» вчера.","Книга «Война и мир","Название \"Проект",
            "Она увидела «Сад","Купил «Телефон","«Мы уже дома.","«Привет.",
            "Я сказал: «Ты «молодец.","Я сказал: «Ты [молодец.",
            "Сказал: «Привет]","Я сказал: «","Я сказал: \"",
            "Я сказал: «Пора домой» и пошёл.","Я сказал: «Тут «цитата»».",
            "Он сказал: «Строка\nбез конца","Я сказал: «Сервер IP",
            "Я сказал: «Версия 1.2."
        );
        check(samples==40,"quotes count");
        // 22 obvious spaces at existing punctuation; no word splitting or fresh punctuation.
        pairs(new String[][]{
            {"Привет,как дела","Привет, как дела"},{"Да,конечно","Да, конечно"},
            {"Нет,спасибо","Нет, спасибо"},{"Дома;позвони","Дома; позвони"},
            {"Вот:пример","Вот: пример"},{"Да , конечно","Да, конечно"},
            {"Согласен ; завтра","Согласен; завтра"},{"Ответ : да","Ответ: да"},
            {"Спасибо !","Спасибо!"},{"Правда ?","Правда?"},
            {"Привет.Мир","Привет. Мир"},{"Хорошо.Завтра","Хорошо. Завтра"},
            {"Сказал «да»,пошёл","Сказал «да», пошёл"},
            {"Сказал «да» , потом","Сказал «да», потом"},
            {"Сделал (быстро),успел","Сделал (быстро), успел"},
            {"Сделал (быстро) , успел","Сделал (быстро), успел"}
        });
        unchanged("Привет, как дела","Да  конечно","ул.Мира","им.Ленина","т.д.","т.е.");
        check(samples==62,"space count");
        // 15 duplicate separator cases: don't collapse emotional punctuation or ellipses.
        pairs(new String[][]{
            {"Да,, конечно","Да, конечно"},{"Нет,,,спасибо","Нет, спасибо"},
            {"Привет,,как дела","Привет, как дела"},{"Сделал;; потом","Сделал; потом"},
            {"Первое;;;второе","Первое; второе"},{"Согласен,,","Согласен,"},
            {"Хорошо;;","Хорошо;"},{"Текст,, и ещё","Текст, и ещё"},
            {"Он сказал «да»,, затем ушёл","Он сказал «да», затем ушёл"}
        });
        unchanged("Да!!!","Ну...","Правда?!","А?!?","Да,; нет","Сейчас…");
        check(samples==77,"duplicate count");
        // 18 parenthesis and square-bracket cases; one clearly missing closure at the end.
        pairs(new String[][]{
            {"Это правда (наверное.","Это правда (наверное)."},
            {"Это правда (наверное","Это правда (наверное)."},
            {"Это факт (точно!","Это факт (точно!)"},
            {"Это факт (точно?","Это факт (точно?)"},
            {"Это факт (возможно…","Это факт (возможно…)"},
            {"Комментарий [наверное.","Комментарий [наверное]."},
            {"Комментарий [наверное","Комментарий [наверное]."},
            {"Пояснение [посмотрим!","Пояснение [посмотрим!]"}
        });
        unchanged("(наверное","[пояснение","Текст (возможно)","Текст [верно]",
            "Текст (слово [слово","Текст (слово]","Текст (",
            "Текст [","Текст (слово «да»","Текст (первая\nстрока");
        check(samples==95,"bracket count");
        // 16 em dash cases; a hyphen, minus and ranges are not changed.
        pairs(new String[][]{
            {"Это—правда","Это — правда"},{"Москва—столица","Москва — столица"},
            {"Мы—друзья","Мы — друзья"},{"Да— конечно","Да — конечно"},
            {"Да —конечно","Да — конечно"},{"Слово—слово","Слово — слово"},
            {"Причина—следствие","Причина — следствие"},{"Ответ —да","Ответ — да"}
        });
        unchanged("Это — правда","по-русски","кто-то","Москва-Санкт-Петербург",
            "5—7","-5","А—Б","Слово – слово");
        check(samples==111,"dash count");
        // 29 protected mixed/technical segments.
        unchanged("Да,, IP 192.168.1.1","Да,, версия 1.1.19","Сайт https://example.org","Путь C:\\Users\\Name",
            "Путь /tmp/файл","Порт server:port","Адрес test@example.org","Почта я@почта.рф",
            "Поставь npm install x,y","USB—C","Время 12:30","Число 1,5","Диапазон 2-4",
            "Формула x=y","Ссылка www.example.org","Метка #тег","Имя файл_name",
            "Код `Да,,нет`","Температура -5","Формула 5%","Кавычки 12\"",
            "Файл test.apk","Версия v2.0","JSON {\"да\":1}","Диапазон 5–7",
            "Точка app.name","Текст a,b","Текст <>","Строка\nПродолжение,,");
        check(samples==140,"protected count");
        // 12 authentic seams (not invented splits); only after full success.
        String[][] seams={
            {"Привет.",". Мир","Привет. Мир"},
            {"Да,",", конечно","Да, конечно"},
            {"Дома;","; позвони","Дома; позвони"},
            {"Стой!","! Осторожно","Стой! Осторожно"},
            {"Ты дома?","? Ответь","Ты дома? Ответь"},
            {"Ну...","... Ладно","Ну... ... Ладно"},
            {"Да!!","! Конечно","Да!! ! Конечно"},
            {"Да,", "; потом","Да, ; потом"},
            {"Порт server:port,",", проверка","Порт server:port, , проверка"},
            {"Да,",", IP","Да, , IP"},
            {"Готово","вторая часть","Готово вторая часть"},
            {"Я","думал","Я думал"}
        };
        for(String[] z:seams){
            samples++;
            eq(z[2],DictationFinalPunctuation.compose(List.of(z[0],z[1]),true),"seam "+samples);
            eq(z[0]+" "+z[1],DictationFinalPunctuation.compose(List.of(z[0],z[1]),false),"raw seam "+samples);
        }
        check(samples==152,"corpus count");
        eq("Да, нет",DictationFinalPunctuation.clean("Да ,,нет",true,true,true),"spaces before duplicate");
        eq("Да, нет",DictationFinalPunctuation.clean(DictationFinalPunctuation.clean("Да ,,нет",true,true,true),true,true,true),"spaces stable");
        eq("Я сказал: «Ты «молодец».",DictationFinalPunctuation.clean("Я сказал: «Ты «молодец».",true,true,true),"nested left intact");
        check(!DictationFinalPunctuation.standalone("Версия 1.2.",""),"technical left");
        check(DictationFinalPunctuation.standalone("",""),"new field");
        check(DictationFinalPunctuation.standalone("Фраза. ",""),"new sentence");
        check(!DictationFinalPunctuation.standalone("Продолжение",""),"append");
        check(!DictationFinalPunctuation.standalone("","текст"),"inside");
        eq("Я сказал «да»",DictationFinalPunctuation.clean("Я сказал «да",true,true,false),"period off");
        // Profanity legacy default, full masks, literal custom text and unchanged non-matches.
        check(DictationProfanity.Mode.stored(null,false)==DictationProfanity.Mode.OFF,"legacy off");
        check(DictationProfanity.Mode.stored(null,true)==DictationProfanity.Mode.PARTIAL,"legacy on");
        check(DictationProfanity.Mode.stored("oops",true)==DictationProfanity.Mode.PARTIAL,"bad pref");
        String raw="Блядь, сука! Потреблять хлеб.";
        String old=DictationProfanity.apply(raw,true);
        eq(old,DictationProfanity.apply(raw,DictationProfanity.Mode.PARTIAL,"unused"),"legacy exact");
        eq(raw,DictationProfanity.apply(raw,DictationProfanity.Mode.OFF,"unused"),"off");
        eq("*****, ****! Потреблять хлеб.",DictationProfanity.apply(raw,DictationProfanity.Mode.FULL_STARS,"unused"),"stars");
        eq("#####, ####! Потреблять хлеб.",DictationProfanity.apply(raw,DictationProfanity.Mode.FULL_HASH,"unused"),"hash");
        eq("[Скрыто], [Скрыто]! Потреблять хлеб.",DictationProfanity.apply(raw,DictationProfanity.Mode.REPLACE,"[Скрыто]"),"custom");
        eq("$слово\\, $слово\\! Потреблять хлеб.",DictationProfanity.apply(raw,DictationProfanity.Mode.REPLACE,"$слово\\"),"literal");
        eq("сука",DictationProfanity.apply("сука",DictationProfanity.Mode.REPLACE,"сука"),"not recursive");
        eq(DictationProfanity.DEFAULT_REPLACEMENT,DictationProfanity.validReplacement(""),"empty");
        eq(DictationProfanity.DEFAULT_REPLACEMENT,DictationProfanity.validReplacement("а\nб"),"no controls");
        String assembled=DictationFinalPunctuation.compose(List.of("Я сказал: «Блядь,",", сука!"),true);
        eq("Я сказал: «Блядь, сука!»",DictationFinalPunctuation.clean(assembled,true,true,true),"cross-chunk quote");
        eq("Я сказал: «#####, ####!»",DictationProfanity.apply(DictationFinalPunctuation.clean(assembled,true,true,true),DictationProfanity.Mode.FULL_HASH,""),"filter last");
        System.out.println("PASS "+samples+" punctuation cases, "+assertions+" assertions including profanity, final composition, disabled and continuation.");
    }
}
