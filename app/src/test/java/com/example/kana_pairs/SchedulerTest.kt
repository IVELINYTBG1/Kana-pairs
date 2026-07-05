package com.example.kana_pairs

import com.example.kana_pairs.domain.CardState
import com.example.kana_pairs.domain.HOUR_MS
import com.example.kana_pairs.domain.MINUTE_MS
import com.example.kana_pairs.domain.Rating
import com.example.kana_pairs.domain.SchedState
import com.example.kana_pairs.domain.Scheduler
import com.example.kana_pairs.domain.currentStreak
import com.example.kana_pairs.domain.dayIndexOf
import com.example.kana_pairs.domain.dayStartMillis
import com.example.kana_pairs.domain.xpFor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SchedulerTest {

    private val now = 1_750_000_000_000L

    private fun newCard() = SchedState(
        state = CardState.NEW, step = 0, ease = Scheduler.START_EASE,
        ivlDays = 0.0, due = 0, lapses = 0, reps = 0,
    )

    private fun reviewCard(ivl: Double, ease: Double = 2.5, lapses: Int = 0) = SchedState(
        state = CardState.REVIEW, step = 0, ease = ease, ivlDays = ivl,
        due = dayStartMillis(dayIndexOf(now)), lapses = lapses, reps = 5,
    )

    @Test
    fun `good on new card advances to second learning step`() {
        val s = Scheduler.answer(newCard(), Rating.GOOD, now, fuzz = false)
        assertEquals(CardState.LEARNING, s.state)
        assertEquals(1, s.step)
        assertEquals(now + 10 * MINUTE_MS, s.due)
        assertEquals(1, s.reps)
    }

    @Test
    fun `again on learning card resets to first step`() {
        val learning = newCard().copy(state = CardState.LEARNING, step = 1)
        val s = Scheduler.answer(learning, Rating.AGAIN, now, fuzz = false)
        assertEquals(CardState.LEARNING, s.state)
        assertEquals(0, s.step)
        assertEquals(now + 1 * MINUTE_MS, s.due)
    }

    @Test
    fun `good at last learning step graduates to one day`() {
        val learning = newCard().copy(state = CardState.LEARNING, step = 1)
        val s = Scheduler.answer(learning, Rating.GOOD, now, fuzz = false)
        assertEquals(CardState.REVIEW, s.state)
        assertEquals(1.0, s.ivlDays, 0.001)
        assertTrue(s.due > now)
        assertTrue(s.due - now <= 30 * HOUR_MS)
    }

    @Test
    fun `easy on new card graduates immediately to four days`() {
        val s = Scheduler.answer(newCard(), Rating.EASY, now, fuzz = false)
        assertEquals(CardState.REVIEW, s.state)
        assertEquals(4.0, s.ivlDays, 0.001)
    }

    @Test
    fun `good review multiplies interval by ease`() {
        val s = Scheduler.answer(reviewCard(ivl = 10.0), Rating.GOOD, now, fuzz = false)
        assertEquals(25.0, s.ivlDays, 0.001)
        assertEquals(2.5, s.ease, 0.001)
    }

    @Test
    fun `hard review is at least previous interval plus one and drops ease`() {
        val s = Scheduler.answer(reviewCard(ivl = 2.0), Rating.HARD, now, fuzz = false)
        assertEquals(3.0, s.ivlDays, 0.001) // 2*1.2=2.4 → bumped to ivl+1
        assertEquals(2.35, s.ease, 0.001)
    }

    @Test
    fun `easy review applies bonus and raises ease`() {
        val s = Scheduler.answer(reviewCard(ivl = 10.0), Rating.EASY, now, fuzz = false)
        assertEquals(33.0, s.ivlDays, 0.001) // 10 * 2.5 * 1.3 = 32.5 → rounds to 33
        assertEquals(2.65, s.ease, 0.001)
    }

    @Test
    fun `again on review lapses into relearning`() {
        val s = Scheduler.answer(reviewCard(ivl = 20.0), Rating.AGAIN, now, fuzz = false)
        assertEquals(CardState.RELEARNING, s.state)
        assertEquals(1, s.lapses)
        assertEquals(2.3, s.ease, 0.001)
        assertEquals(1.0, s.ivlDays, 0.001) // Anki default: lapse restarts the interval
        assertEquals(now + 10 * MINUTE_MS, s.due)
        assertFalse(s.leech)
    }

    @Test
    fun `ease never drops below floor`() {
        val s = Scheduler.answer(reviewCard(ivl = 10.0, ease = 1.3), Rating.HARD, now, fuzz = false)
        assertEquals(1.3, s.ease, 0.001)
    }

    @Test
    fun `eighth lapse flags a leech`() {
        val s = Scheduler.answer(reviewCard(ivl = 5.0, lapses = 7), Rating.AGAIN, now, fuzz = false)
        assertEquals(8, s.lapses)
        assertTrue(s.leech)
    }

    @Test
    fun `relearning good returns to review`() {
        val relearning = SchedState(
            state = CardState.RELEARNING, step = 0, ease = 2.3, ivlDays = 1.0,
            due = now, lapses = 1, reps = 6,
        )
        val s = Scheduler.answer(relearning, Rating.GOOD, now, fuzz = false)
        assertEquals(CardState.REVIEW, s.state)
        assertEquals(1.0, s.ivlDays, 0.001)
    }

    @Test
    fun `preview labels match anki defaults for a new card`() {
        val card = newCard()
        assertEquals("1m", Scheduler.previewLabel(card, Rating.AGAIN, now))
        assertEquals("10m", Scheduler.previewLabel(card, Rating.GOOD, now))
        assertEquals("4d", Scheduler.previewLabel(card, Rating.EASY, now))
    }

    @Test
    fun `streak counts consecutive days and survives until end of today`() {
        assertEquals(3, currentStreak(listOf(100L, 99L, 98L), today = 100L))
        assertEquals(3, currentStreak(listOf(100L, 99L, 98L), today = 101L)) // yesterday: still alive
        assertEquals(0, currentStreak(listOf(99L, 98L), today = 101L)) // broken
        assertEquals(0, currentStreak(emptyList(), today = 100L))
        assertEquals(1, currentStreak(listOf(50L, 40L, 39L), today = 50L))
    }

    @Test
    fun `xp rewards effort but favors success`() {
        assertEquals(2, xpFor(Rating.AGAIN))
        assertEquals(5, xpFor(Rating.HARD))
        assertEquals(10, xpFor(Rating.GOOD))
        assertEquals(10, xpFor(Rating.EASY))
    }
}
