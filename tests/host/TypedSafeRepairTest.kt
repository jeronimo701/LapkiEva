package ru.govorun.keyboard.suggestions

import java.io.File

fun main(args: Array<String>) {
    val words = mapOf("привет" to 600000, "как" to 1000000, "дела" to 400000, "земля" to 200000, "зима" to 120000)
    fun c(w: String) = words[w] ?: 0
    check(TypedSafeRepair.choose("пивет", emptyList(), ::c) { false } == "привет")
    check(TypedSafeRepair.choose("какдела", emptyList(), ::c) { false } == "как дела")
    check(TypedSafeRepair.choose("зимя", listOf(null,null,null,'а'), ::c) { false } == "зима")
    check(TypedSafeRepair.choose("привет", emptyList(), ::c) { false } == null)
    check(TypedSafeRepair.choose("какДела", emptyList(), ::c) { false } == null)
    check(TypedSafeRepair.choose("пивет", emptyList(), ::c) { true } == null)
    check(TypedSafeRepair.completion("прив", listOf("привет" to 600000, "привод" to 5000), false) == "привет")
    check(TypedSafeRepair.completion("прив", listOf("привет" to 600000, "привод" to 100000), false) == null)
    check(TypedSafeRepair.completion("прив", listOf("привет" to 600000), true) == null)
    val table = RupTable(File(args[0]).readBytes(), true)
    val dictionary = HashMap<String,Int>(table.size)
    for (id in 0 until table.size) dictionary[table.word(id)] = table.frequency(id)
    fun real(w: String) = dictionary[w] ?: 0
    for (word in listOf("привет", "пивет", "как", "дела", "какдела", "зимя", "зима")) println("REAL $word: ${real(word)}")
    for (word in listOf("пивет", "какдела", "зимя")) println("REAL_REPAIR $word -> ${TypedSafeRepair.choose(word, if (word == "зимя") listOf(null,null,null,'а') else emptyList(), ::real) { false }}")
    check(TypedSafeRepair.choose("пивет", emptyList(), ::real) { false } == "привет")
    check(TypedSafeRepair.choose("какдела", emptyList(), ::real) { false } == "как дела")
    check(TypedSafeRepair.choose("привеь", listOf(null,null,null,null,null,'т'), ::real) { false } == "привет")
    println("TYPED SAFE REPAIR 12 assertions PASS; real dictionary ${table.size}")
}
