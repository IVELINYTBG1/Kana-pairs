package com.example.kana_pairs

import com.example.kana_pairs.domain.CUSTOM_ID_BASE
import com.example.kana_pairs.domain.CardDto
import com.example.kana_pairs.domain.CardType
import com.example.kana_pairs.domain.Category
import com.example.kana_pairs.domain.LogDto
import com.example.kana_pairs.domain.Script
import com.example.kana_pairs.domain.Snapshot
import com.example.kana_pairs.domain.TombDto
import com.example.kana_pairs.domain.planMerge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncMergeTest {

    private fun seedCard(id: Int, reps: Int = 0, modifiedAt: Long = 0) = CardDto(
        id = id, type = CardType.KANA, script = Script.HIRAGANA,
        front = "あ", pair = "ア", romaji = "a", meaning = "",
        category = Category.BASIC, ord = id, reps = reps, modifiedAt = modifiedAt,
    )

    private fun customCard(id: Int, front: String, meaning: String, modifiedAt: Long = 0) = CardDto(
        id = id, type = CardType.WORD, script = Script.MIXED,
        front = front, pair = "", romaji = "x", meaning = meaning,
        category = Category.CUSTOM, ord = -id, modifiedAt = modifiedAt,
    )

    private fun log(cardId: Int, ts: Long) =
        LogDto(cardId = cardId, ts = ts, dayIdx = 1, rating = 3, xp = 10, stateAfter = 1, ivlAfter = 0.0)

    private fun snap(
        cards: List<CardDto> = emptyList(),
        logs: List<LogDto> = emptyList(),
        tombs: List<TombDto> = emptyList(),
    ) = Snapshot("test", cards, logs, tombs)

    @Test
    fun `fresh device pulls everything`() {
        val remote = snap(cards = listOf(seedCard(1), customCard(CUSTOM_ID_BASE + 5, "ねこ", "cat")), logs = listOf(log(1, 100)))
        val result = planMerge(snap(), remote)
        assertEquals(2, result.plan.upsertCards.size)
        assertEquals(1, result.plan.insertLogs.size)
        assertEquals(2, result.stats.newCards)
    }

    @Test
    fun `newer state wins by modifiedAt`() {
        val local = snap(cards = listOf(seedCard(1, reps = 2, modifiedAt = 100)))
        val remote = snap(cards = listOf(seedCard(1, reps = 5, modifiedAt = 200)))
        val result = planMerge(local, remote)
        assertEquals(1, result.plan.upsertCards.size)
        assertEquals(5, result.plan.upsertCards[0].reps)
        assertEquals(1, result.stats.updatedCards)
    }

    @Test
    fun `older remote state is ignored`() {
        val local = snap(cards = listOf(seedCard(1, reps = 5, modifiedAt = 200)))
        val remote = snap(cards = listOf(seedCard(1, reps = 2, modifiedAt = 100)))
        val result = planMerge(local, remote)
        assertTrue(result.plan.upsertCards.isEmpty())
        assertTrue(result.stats.isNoop)
    }

    @Test
    fun `tombstone deletes local card and blocks incoming copy`() {
        val local = snap(cards = listOf(seedCard(7, modifiedAt = 50)))
        val remote = snap(
            cards = listOf(seedCard(7, modifiedAt = 60)),
            tombs = listOf(TombDto(7, 100)),
        )
        val result = planMerge(local, remote)
        assertEquals(listOf(7), result.plan.deleteCardIds)
        assertTrue(result.plan.upsertCards.isEmpty())
    }

    @Test
    fun `restore after deletion survives because it is newer than the tombstone`() {
        val local = snap(cards = listOf(seedCard(7, modifiedAt = 200)), tombs = listOf(TombDto(7, 100)))
        val remote = snap(tombs = listOf(TombDto(7, 100)))
        val result = planMerge(local, remote)
        assertTrue(result.plan.deleteCardIds.isEmpty())
    }

    @Test
    fun `same custom word under different ids merges by content`() {
        val local = snap(cards = listOf(customCard(CUSTOM_ID_BASE + 1, "ねこ", "cat", modifiedAt = 100)))
        val remote = snap(cards = listOf(customCard(CUSTOM_ID_BASE + 999, "ねこ", "cat", modifiedAt = 200)))
        val result = planMerge(local, remote)
        assertEquals(1, result.plan.upsertCards.size)
        // Keeps the local key so no duplicate appears.
        assertEquals(CUSTOM_ID_BASE + 1, result.plan.upsertCards[0].id)
        assertEquals(0, result.stats.newCards)
        assertEquals(1, result.stats.updatedCards)
    }

    @Test
    fun `different custom word colliding on id is re-keyed`() {
        val local = snap(cards = listOf(customCard(CUSTOM_ID_BASE + 1, "ねこ", "cat")))
        val remote = snap(cards = listOf(customCard(CUSTOM_ID_BASE + 1, "いぬ", "dog")))
        val result = planMerge(local, remote)
        assertEquals(1, result.plan.upsertCards.size)
        val added = result.plan.upsertCards[0]
        assertTrue(added.id != CUSTOM_ID_BASE + 1)
        assertEquals("いぬ", added.front)
    }

    @Test
    fun `review logs union without duplicates`() {
        val local = snap(logs = listOf(log(1, 100), log(1, 200)))
        val remote = snap(logs = listOf(log(1, 200), log(1, 300), log(2, 100)))
        val result = planMerge(local, remote)
        assertEquals(2, result.plan.insertLogs.size)
        assertEquals(2, result.stats.newLogs)
    }

    @Test
    fun `two-way merge converges`() {
        val a = snap(
            cards = listOf(seedCard(1, reps = 3, modifiedAt = 300), customCard(CUSTOM_ID_BASE + 1, "ねこ", "cat", 100)),
            logs = listOf(log(1, 1), log(1, 2)),
        )
        val b = snap(
            cards = listOf(seedCard(1, reps = 1, modifiedAt = 100), customCard(CUSTOM_ID_BASE + 2, "いぬ", "dog", 100)),
            logs = listOf(log(1, 3)),
        )
        val aResult = planMerge(a, b)
        val bResult = planMerge(b, a)
        // A gains B's custom word + B's log; B gains A's fresher seed state, custom word and logs.
        assertEquals(1, aResult.stats.newCards)
        assertEquals(1, aResult.stats.newLogs)
        assertEquals(1, bResult.stats.newCards)
        assertEquals(1, bResult.stats.updatedCards)
        assertEquals(2, bResult.stats.newLogs)
    }
}
