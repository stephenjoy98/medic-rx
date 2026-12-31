package io.github.stephenjoy98.medicrx.scan

/**
 * Finds the lot that enough pictures agree on. Some letters of a stamp look alike (9 and S), and each picture is read in a few ways that
 * don't all make the same mistake. Pure Kotlin, so what the camera read on real boxes can be tried in unit tests.
 */
class LotVote {
    /** How much speaks for each lot read so far; one picture gives 1 in all. */
    private val votes = LinkedHashMap<String, Float>()

    fun clear() = votes.clear()

    /**
     * What one picture showed, in each way it was read (null = no lot). Returns the lot to ask about, or null while it's too close to say;
     * after six pictures it's the one read most.
     *
     * The first way is the box as it is. That's the same every time, so it can make its mistake every time: what was made easier to read
     * counts twice as much. But drawing print anew can lose letters ("471" of "B4471"), so a piece of what's on the box as it is says
     * nothing against the whole.
     */
    fun add(read: List<String?>): String? {
        val asIs = read.firstOrNull()
        val ways = read.mapIndexedNotNull { i, lot -> lot?.takeIf { i == 0 || asIs == null || it == asIs || it !in asIs }?.let { it to if (i == 0) 1f else 2f } }
        val sum = ways.map { it.second }.sum()
        for ((lot, weight) in ways) votes.merge(lot, weight / sum, Float::plus)
        // A last letter that stands apart is often missed, but not made up: "10523" speaks for "10523K" as well.
        val order = votes.map { (lot, n) -> lot to n + if (lot.last().isLetter()) votes[lot.dropLast(1)] ?: 0f else 0f }.sortedByDescending { it.second }
        val (first, most) = order.firstOrNull() ?: return null
        val next = order.drop(1).firstOrNull { it.first != first.dropLast(1) }?.second ?: 0f
        if (most < 1.6f || most < 1.9f * next && votes.values.sum() < 5.9f) return null
        return first
    }

    companion object {
        /**
         * [lot] as [StampNet] read it, which takes every O for a zero, with the letter back where the text reader saw one among letters in the
         * same lot. Beside a figure it stays a zero: there the text reader is the one that mixes them up.
         */
        fun withLetterO(lot: String, seen: Collection<String>): String {
            val other = seen.firstOrNull { it != lot && it.replace('O', '0') == lot } ?: return lot
            return String(CharArray(lot.length) { i -> if (other[i] == 'O' && listOfNotNull(other.getOrNull(i - 1), other.getOrNull(i + 1)).all(Char::isLetter)) 'O' else lot[i] })
        }
    }
}
