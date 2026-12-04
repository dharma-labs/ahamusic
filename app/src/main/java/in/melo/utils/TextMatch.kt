package `in`.melo.utils

import java.text.Normalizer

private val MARKS = Regex("\\p{Mn}+")

/** Lower case without accents, for comparing what someone typed with titles and names. */
fun String.foldForSearch(): String = Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(MARKS, "")

/**
 * What was typed, folded and split once.
 *
 * Filtering a library asks the same question of a few thousand rows, and normalising the query again
 * for every one of them was more of a keystroke than comparing it ever was.
 */
class SearchNeedle private constructor(private val words: List<String>) {
    /** True when nothing searchable was typed, which every row passes. */
    val blank: Boolean get() = words.isEmpty()

    /** Every word of the query appears somewhere in [fields], ignoring case and accents. */
    fun inAny(vararg fields: String): Boolean {
        if (words.isEmpty()) return true
        val text = fields.joinToString(" ").foldForSearch()
        return words.all(text::contains)
    }

    companion object {
        fun of(query: String): SearchNeedle =
            SearchNeedle(query.foldForSearch().split(' ').filter(String::isNotBlank))
    }
}

/** Every word of [query] appears in one of [fields], ignoring case and accents. A blank query matches. */
fun matchesWords(query: String, vararg fields: String): Boolean = SearchNeedle.of(query).inAny(*fields)
