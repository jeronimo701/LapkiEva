package ru.govorun.keyboard.suggestions

import java.io.File

fun main(args: Array<String>) {
    val base = File(args[0])
    fun bytes(name: String) = File(base, "russian-$name").readBytes()
    val lex = TypedLexicon(bytes("suggestions.rup"))
    val yo = RussianYoSpellings(lex, bytes("yo-spellings.bin"))
    val usage = RussianShortUsage(bytes("short-usage.bin"))
    var checks = 0
    fun verify(condition: Boolean, label: String) { check(condition) { label }; checks++ }
    for (word in listOf("елка", "еще", "самолет", "береза")) {
        val restored = yo.restore(word)
        println("YO: $word -> $restored")
        verify(restored != null && restored.contains('ё'), "expected unambiguous ё: $word")
    }
    for (word in listOf("все", "осел", "перед", "мел", "не")) {
        verify(yo.restore(word) == null, "ambiguous/literal: $word")
    }
    verify(!yo.allowsAutomaticSpelling("все", "всё"), "ambiguous spelling rejected")
    verify(!yo.allowsAutomaticSpelling("всё", "все"), "literal ё protected")
    verify(yo.allowsAutomaticSpelling("елка", "ёлка"), "unambiguous spelling permitted")
    verify((null as RussianYoSpellings?).allowsAutomaticSpelling("елка","ёлка").not(), "missing evidence fails safely")
    val damaged = bytes("yo-spellings.bin").apply { this[8] = (this[8].toInt() xor 1).toByte() }
    verify(runCatching { RussianYoSpellings(lex, damaged) }.isFailure, "bad hash refused")
    verify(runCatching { RussianYoSpellings(lex, bytes("yo-spellings.bin").dropLast(1).toByteArray()) }.isFailure, "truncated bitmap refused")
    verify(usage.afterComma("не") >= 0, "common short form known")
    verify(runCatching { RussianShortUsage(byteArrayOf(1,2,3,4)) }.isFailure, "bad RSU1 refused")
    val context = RussianWordContext(bytes("suggestions.ruc"), lex)
    val conversation = RussianWordContext(bytes("conversation.ruc"), lex, collectIncoming = false)
    val literals = RussianLiteralForms(bytes("literal-forms.bin"), lex)
    val ranker = loadRussianCorrectionModel(lex, context, conversation, literals) { File(base, "russian-$it").inputStream() }
    verify(ranker.shortNeighbors != null, "RSU1 attached to production model")
    val short = ranker.shortNeighbors!!
    fun taps(word:String) = word.map { letter -> listOf(TypedLexicon.TapOption(letter,0f)) }
    verify(short.choose("не",listOf("я"),taps("не"),true,false){false} == null, "valid short preserved")
    verify(short.choose("цф",listOf("я"),taps("цф"),false,false){false} == null, "slow typing abstains")
    verify(short.choose("цф",emptyList(),taps("цф"),true,false){false} == null, "missing history abstains")
    verify(short.choose("цф",listOf("я"),emptyList(),true,false){false} == null, "missing taps abstains")
    verify(short.choose("цф",listOf("я"),taps("цф"),true,false){true} == null, "cancelled abstains")
    // Search the real dictionary through the exact migrated model. The winning form must be a dictionary word
    // and the automatic decision must be reproducible with the same evidence.
    val chars = ('а'..'я').toList()
    var actual: Pair<String,ShortNeighborChoice>? = null
    loop@ for (lead in listOf("я","ты","он","это","что")) {
        for (x in chars) for (y in chars) {
            val raw = "$x$y"
            val choice = short.choose(raw,listOf(lead),taps(raw),true,false){false} ?: continue
            if (choice.automatic) {
                println("SHORT auto: $lead $raw -> ${choice.word}")
                verify(lex.contextId(choice.word)!=null,"winner belongs to bound vocabulary")
                verify(short.choose(raw,listOf(lead),taps(raw),true,false){false}==choice,"stable")
                actual=raw to choice
                break@loop
            }
        }
    }
    verify(actual != null, "real automatic short correction exercised")
    // Direct production multi-edit candidate search: no typo or cancelled request can fabricate results.
    val candidates=lex.tapCandidates()
    verify(candidates.twoExtraTaps("коротко",{0}){false}.isEmpty(),"length gate")
    verify(candidates.twoExtraTaps("проверрряем",{0}){true}.isEmpty(),"cancelled multi-edit")
    val testWord="проверяем"
    val raw="провверяемм"
    val alternatives=candidates.twoExtraTaps(raw,{0}){false}
    verify(alternatives.any{it.word==testWord},"real RUP multi-edit candidate")
    println("stage15: $checks live-dictionary checks passed")
}
