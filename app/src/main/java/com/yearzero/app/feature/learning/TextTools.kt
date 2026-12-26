package com.yearzero.app.feature.learning

import kotlin.math.ln
import kotlin.math.sqrt

/** Direct port of Intellora's rag/chunker.py. */
object TextChunker {
    private val BLOCKS = Regex("""\n\s*\n|(?=^#{1,6} )""", RegexOption.MULTILINE)
    private val SPACE = Regex("""\s+""")

    fun chunk(text: String, maxWords: Int = 350, overlap: Int = 45): List<String> {
        val chunks = ArrayList<String>()
        var current = ArrayList<String>()
        for (block in text.trim().split(BLOCKS)) {
            var words = block.split(SPACE).filter { it.isNotEmpty() }
            if (words.isEmpty()) continue
            if (current.size + words.size > maxWords && current.isNotEmpty()) {
                chunks += current.joinToString(" ")
                current = ArrayList(current.takeLast(overlap))
            }
            while (words.size + current.size > maxWords) {
                val take = maxWords - current.size
                current.addAll(words.take(take))
                words = words.drop(take)
                chunks += current.joinToString(" ")
                current = ArrayList(current.takeLast(overlap))
            }
            current.addAll(words)
        }
        val rest = current.joinToString(" ")
        if (rest.isNotEmpty() && rest != chunks.lastOrNull()) chunks += rest
        return chunks
    }
}

/** Offline keyword search helpers: an FTS query, then TF-IDF ranking of what it returned. */
object LexicalSearch {
    private val WORD = Regex("""[\p{L}\p{N}]+""")
    val STOP_WORDS = setOf(
        "a", "an", "and", "are", "as", "at", "be", "been", "but", "by", "can", "did", "do", "does", "for", "from", "had",
        "has", "have", "how", "i", "if", "in", "into", "is", "it", "its", "me", "my", "of", "on", "or", "our", "so", "such",
        "than", "that", "the", "their", "them", "then", "there", "these", "they", "this", "to", "was", "we", "were", "what",
        "when", "where", "which", "who", "why", "will", "with", "you", "your", "about", "also", "may", "more", "most", "not",
        "other", "some", "used", "using", "between", "each", "one", "two", "over", "tell", "explain"
    )

    fun terms(text: String): List<String> =
        WORD.findAll(text.lowercase()).map { it.value }.filter { it.length > 1 && it !in STOP_WORDS }.toList()

    /** A safe FTS4 MATCH expression, or null when nothing in [query] is searchable. */
    fun matchExpression(query: String): String? =
        terms(query).distinct().take(12).takeIf { it.isNotEmpty() }?.joinToString(" OR ") { "\"$it\"" }

    /** Best matches first; documents sharing no term with [query] are dropped. */
    fun <T> rank(query: String, documents: List<T>, limit: Int, textOf: (T) -> String): List<T> {
        val wanted = terms(query).toSet()
        if (wanted.isEmpty() || documents.isEmpty()) return emptyList()
        val counts = documents.map { doc -> terms(textOf(doc)).groupingBy { it }.eachCount() }
        val idf = wanted.associateWith { term -> ln(1.0 + documents.size.toDouble() / (1 + counts.count { term in it })) }
        return documents.indices
            .map { i ->
                val length = sqrt(counts[i].values.sumOf { it.toDouble() }).coerceAtLeast(1.0)
                val score = wanted.sumOf { term -> (counts[i][term] ?: 0).let { n -> if (n == 0) 0.0 else (1 + ln(n.toDouble())) * idf.getValue(term) } }
                i to score / sqrt(length)
            }
            .filter { it.second > 0 }
            .sortedByDescending { it.second }
            .take(limit)
            .map { documents[it.first] }
    }
}

/** Makes stored source passages pleasant to read when they are shown without AI. */
object SourceText {
    private val HEADING = Regex("""={2,}[^=\n]+={2,}""")
    private val SENTENCE_END = Regex("""(?<=[.!?])\s+""")

    /** Drops wiki heading marks, and the half sentence an overlapping chunk starts with. */
    fun readable(content: String): String {
        val clean = content.replace(HEADING, " ").replace(Regex("""[ \t]+"""), " ").trim()
        if (clean.firstOrNull()?.isLowerCase() != true) return clean
        return clean.split(SENTENCE_END, limit = 2).getOrNull(1)?.trim() ?: clean
    }

    /** Starts at the first sentence that mentions something from [query]. */
    fun excerpt(content: String, query: String, maxChars: Int = 400): String {
        val sentences = readable(content).split(SENTENCE_END)
        val wanted = LexicalSearch.terms(query).toSet()
        val start = sentences.indexOfFirst { s -> LexicalSearch.terms(s).any { it in wanted } }.coerceAtLeast(0)
        val text = sentences.drop(start).joinToString(" ")
        return if (text.length <= maxChars) text else text.take(maxChars).substringBeforeLast(' ') + "…"
    }
}

data class DraftCard(val question: String, val answer: String)

data class DraftQuestion(
    val question: String, val options: List<String>, val correctIndex: Int, val explanation: String, val concept: String
)

/** Builds a fill-in-the-blank check from real source text when no AI is available. */
object ClozeQuiz {
    private val SENTENCE = Regex("""(?<=[.!?])\s+""")
    private val WORD = Regex("""\p{L}[\p{L}-]{4,}""")

    /** A blank is never a word from [about], which would give the answer away. */
    fun build(text: String, count: Int = 5, about: String = ""): List<DraftQuestion> {
        val given = LexicalSearch.terms(about)
        val sentences = text.replace(Regex("""==+[^=\n]+==+|[#*_`>]"""), " ").replace(Regex("""\s+"""), " ")
            .split(SENTENCE).map { it.trim() }
            .filter { s -> s.length in 50..260 && s.last() in ".!?" }
            .distinct()
        val frequency = WORD.findAll(sentences.joinToString(" ")).map { it.value.lowercase() }
            .filter { w -> w !in LexicalSearch.STOP_WORDS && given.none { related(it, w) } }.groupingBy { it }.eachCount()
        // Key terms recur, but aren't so common that they say nothing.
        val terms = frequency.filterValues { it >= 2 }.keys.sortedWith(compareByDescending<String> { frequency.getValue(it) }.thenBy { it }).take(40)
        if (terms.size < 4) return emptyList()

        val questions = ArrayList<DraftQuestion>()
        val used = HashSet<String>()
        for (sentence in sentences) {
            if (questions.size == count) break
            val inSentence = WORD.findAll(sentence).map { it.value }.toList()
            val answer = inSentence.firstOrNull { it.lowercase() in terms && it.lowercase() !in used } ?: continue
            val key = answer.lowercase()
            val present = inSentence.map { it.lowercase() }.toSet()
            val wrong = terms.filter { term -> present.none { related(it, term) } }
                .let { pool -> if (pool.size < 3) return@let emptyList() else rotate(pool, questions.size * 3).take(3) }
            if (wrong.size < 3) continue
            used += key
            val correctIndex = (sentence.length + questions.size) % 4
            val options = wrong.toMutableList().apply { add(correctIndex, key) }
            questions += DraftQuestion(
                question = "Fill the blank: " + sentence.replace(Regex("""\b${Regex.escape(answer)}\b""", RegexOption.IGNORE_CASE), "_____"),
                options = options, correctIndex = correctIndex, explanation = sentence, concept = key
            )
        }
        return questions
    }

    /** "network" and "networks" would both be right. */
    private fun related(a: String, b: String): Boolean = a.take(5) == b.take(5)

    private fun rotate(list: List<String>, by: Int): List<String> = list.indices.map { list[(it + by) % list.size] }
}
