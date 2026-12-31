package io.github.stephenjoy98.medicrx

import io.github.stephenjoy98.medicrx.scan.LotVote
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** What ML Kit read on the boxes in tools/smoke, picture by picture: as it is, then drawn anew. */
class LotVoteTest {
    /** The lot asked about after showing [pictures] over and over, and after how many. */
    private fun ask(vararg pictures: List<String?>): Pair<String, Int>? {
        val vote = LotVote()
        for (n in 1..6) vote.add(pictures[(n - 1) % pictures.size])?.let { return it to n }
        return null
    }

    @Test fun plainPrint() = assertEquals("K23A17" to 2, ask(listOf("K23A17", "K23A17")))

    @Test fun printThatLosesLettersWhenDrawn() = assertEquals("B4471" to 2, ask(listOf("B4471", "471")))

    /** Whichever of the drawings comes first. */
    @Test fun printThatIsAlsoMisreadWhenDrawn() {
        val lost = listOf("B4471", "471"); val wrong = listOf("B4471", "1471")
        for (order in listOf(listOf(lost, lost, wrong), listOf(lost, wrong, lost), listOf(wrong, lost, lost), listOf(wrong, wrong, lost), listOf(lost, wrong, wrong)))
            assertEquals("B4471", ask(*order.toTypedArray())?.first)
    }

    /** Read wrong as it is, the same way every time, and right when drawn. */
    @Test fun wideStamp() = assertEquals("497090" to 3, ask(listOf("49POSO", "497090")))

    @Test fun oneDrawingInThreeIsWrong() = assertEquals("K93095" to 3, ask(listOf(null, "K9BO95"), listOf(null, "K93095"), listOf(null, "K93095")))

    @Test fun lastLetterThatStandsApart() = assertEquals("10523K", ask(listOf("10523", "10523K"), listOf("10523", null))?.first)

    @Test fun nothingToAsk() = assertNull(ask(listOf(null, null)))

    @Test fun startsAfresh() {
        val vote = LotVote()
        vote.add(listOf("A1234"))
        vote.clear()
        assertNull(vote.add(listOf("A1234")))
    }
}
