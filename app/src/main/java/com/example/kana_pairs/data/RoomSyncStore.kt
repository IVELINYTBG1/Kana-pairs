package com.example.kana_pairs.data

import com.example.kana_pairs.domain.MergePlan
import com.example.kana_pairs.domain.Snapshot
import com.example.kana_pairs.domain.TombDto

/** Bridges the pure sync engine to the Room database. Shared by phone/TV and Wear. */
class RoomSyncStore(private val dao: KanaDao, private val deviceName: String) {

    suspend fun snapshot(): Snapshot = Snapshot(
        device = deviceName,
        cards = dao.allCardsOnce().map { it.toDto() },
        logs = dao.allLogsOnce().map { it.toDto() },
        tombs = dao.allTombstones().map { TombDto(it.cardId, it.deletedAt) },
    )

    suspend fun apply(plan: MergePlan) {
        if (plan.deleteCardIds.isNotEmpty()) dao.deleteCardsByIds(plan.deleteCardIds)
        if (plan.upsertCards.isNotEmpty()) dao.upsertCards(plan.upsertCards.map { it.toCard() })
        if (plan.insertLogs.isNotEmpty()) dao.insertLogs(plan.insertLogs.map { it.toLog() })
        if (plan.upsertTombs.isNotEmpty()) {
            dao.upsertTombstones(plan.upsertTombs.map { Tombstone(it.cardId, it.deletedAt) })
        }
    }
}
