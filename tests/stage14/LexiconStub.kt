package ru.govorun.keyboard.suggestions
internal class TypedLexicon(entries: Map<String, Int>) {
    private val rows = entries.entries.sortedBy { it.key }
    val size get() = rows.size
    companion object { fun key(word:String) = word.lowercase().replace('ё','е') }
    fun frequency(id:Int) = rows[id].value
    fun characterCount(id:Int) = rows[id].key.length
    fun word(id:Int) = rows[id].key
    fun prefixIds(prefix:String):IntRange {
        val matches = rows.indices.filter{rows[it].key.startsWith(prefix)}
        return if(matches.isEmpty()) 0 until 0 else matches.first()..matches.last()
    }
}
