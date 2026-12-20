package uz.lexsim.app.lab

import java.util.Locale

private val apostrophes = Regex("[‘’ʻʼ`´']")
private val separators = Regex("[^\\p{L}\\p{N}]+")

/** Слова без регистра, знаков и апострофов: их движки пишут по-разному, смысл от этого не меняется. */
fun spokenWords(text: String): List<String> =
    text.lowercase(Locale.ROOT).replace(apostrophes, "").replace('ё', 'е').split(separators).filter { it.isNotEmpty() }

/** Сколько слов надо заменить, вставить или убрать, чтобы из [heard] получилось [expected]. */
fun wordErrors(expected: String, heard: String): Int {
    val target = spokenWords(heard)
    var row = IntArray(target.size + 1) { it }
    spokenWords(expected).forEachIndexed { index, word ->
        val next = IntArray(target.size + 1)
        next[0] = index + 1
        target.forEachIndexed { column, other ->
            val replaced = row[column] + if (word == other) 0 else 1
            next[column + 1] = minOf(replaced, row[column + 1] + 1, next[column] + 1)
        }
        row = next
    }
    return row.last()
}
