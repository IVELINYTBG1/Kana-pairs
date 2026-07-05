package com.example.kana_pairs.domain

import kotlin.random.Random

/**
 * Account-free sync: devices on the same network exchange full snapshots and
 * merge. Newest change wins per card (modifiedAt), deletions travel as
 * tombstones, review logs are unioned — which is what makes streak and XP
 * converge, since both are derived from the log.
 *
 * Everything here is pure Kotlin so the Android app, the Wear app and the
 * Linux desktop app all share one implementation.
 */

object CardType {
    const val KANA = 0
    const val WORD = 1
}

object Script {
    const val HIRAGANA = 0
    const val KATAKANA = 1
    const val MIXED = 2
}

object Category {
    const val BASIC = 0
    const val DAKUTEN = 1
    const val COMBO = 2
    const val ESSENTIAL = 3
    const val TECH = 4
    /** User-added words. Random ids ≥ [CUSTOM_ID_BASE] so they can't collide with seed ids. */
    const val CUSTOM = 5
}

const val CUSTOM_ID_BASE = 100_000

const val SYNC_VERSION = 1
const val SYNC_DEFAULT_PORT = 8765
const val SYNC_SERVICE_TYPE = "_kanapairs._tcp."

data class CardDto(
    val id: Int,
    val type: Int,
    val script: Int,
    val front: String,
    val pair: String,
    val romaji: String,
    val meaning: String,
    val category: Int,
    val ord: Int,
    val state: Int = 0,
    val step: Int = 0,
    val ease: Double = Scheduler.START_EASE,
    val ivl: Double = 0.0,
    val due: Long = 0,
    val lapses: Int = 0,
    val reps: Int = 0,
    val suspended: Boolean = false,
    val firstReviewDay: Long = -1,
    val modifiedAt: Long = 0,
)

data class LogDto(
    val cardId: Int,
    val ts: Long,
    val dayIdx: Long,
    val rating: Int,
    val xp: Int,
    val stateAfter: Int,
    val ivlAfter: Double,
)

data class TombDto(val cardId: Int, val deletedAt: Long)

data class Snapshot(
    val device: String,
    val cards: List<CardDto>,
    val logs: List<LogDto>,
    val tombs: List<TombDto>,
)

data class MergePlan(
    val upsertCards: List<CardDto>,
    val deleteCardIds: List<Int>,
    val insertLogs: List<LogDto>,
    val upsertTombs: List<TombDto>,
)

data class MergeStats(val newCards: Int, val updatedCards: Int, val deletedCards: Int, val newLogs: Int) {
    val isNoop get() = newCards == 0 && updatedCards == 0 && deletedCards == 0 && newLogs == 0
    override fun toString() =
        if (isNoop) "already in sync"
        else "+$newCards cards, $updatedCards updated, $deletedCards removed, +$newLogs reviews"
}

data class MergeResult(val plan: MergePlan, val stats: MergeStats)

fun newCustomCardId(isTaken: (Int) -> Boolean): Int {
    while (true) {
        val id = Random.nextInt(CUSTOM_ID_BASE, Int.MAX_VALUE)
        if (!isTaken(id)) return id
    }
}

private fun identity(c: CardDto) = c.front + "\u0001" + c.meaning

/**
 * Computes what [local] must change to absorb [remote]. Running the same on
 * both sides (with the roles swapped) converges both databases.
 */
fun planMerge(local: Snapshot, remote: Snapshot): MergeResult {
    // Union of tombstones, newest deletion wins.
    val tombs = HashMap<Int, Long>()
    for (t in local.tombs) tombs.merge(t.cardId, t.deletedAt, ::maxOf)
    for (t in remote.tombs) tombs.merge(t.cardId, t.deletedAt, ::maxOf)

    val localById = local.cards.associateBy { it.id }
    val localCustomByIdentity = local.cards
        .filter { it.category == Category.CUSTOM }
        .associateBy { identity(it) }
    val usedIds = HashSet<Int>(localById.keys)

    val upserts = ArrayList<CardDto>()
    var newCards = 0
    var updatedCards = 0

    for (rc in remote.cards) {
        val deletedAt = tombs[rc.id]
        if (deletedAt != null && deletedAt > rc.modifiedAt) continue

        // Custom cards match by content only: an id collision with a different
        // word must re-key, not overwrite.
        val lc = if (rc.category == Category.CUSTOM) {
            localCustomByIdentity[identity(rc)]
        } else {
            localById[rc.id]
        }

        if (lc == null) {
            // Custom id collision with a *different* local card: re-key the incoming one.
            val taken = localById[rc.id]
            val card = if (taken != null && rc.category == Category.CUSTOM) {
                val id = newCustomCardId { it in usedIds }
                rc.copy(id = id, ord = -id)
            } else rc
            usedIds.add(card.id)
            upserts.add(card)
            newCards++
        } else if (rc.modifiedAt > lc.modifiedAt || (rc.modifiedAt == lc.modifiedAt && rc.reps > lc.reps)) {
            // Remote is fresher: take its state but keep the local key & queue position.
            upserts.add(rc.copy(id = lc.id, ord = lc.ord))
            updatedCards++
        }
    }

    // Tombstones (from either side) that out-date a local card delete it.
    val deleteIds = local.cards
        .filter { lc -> (tombs[lc.id] ?: Long.MIN_VALUE) > lc.modifiedAt }
        .map { it.id }

    // Review log union, keyed by (cardId, ts).
    val seen = HashSet<Long>()
    fun key(cardId: Int, ts: Long) = cardId * 1_000_003L xor ts
    for (l in local.logs) seen.add(key(l.cardId, l.ts))
    val newLogs = remote.logs.filter { seen.add(key(it.cardId, it.ts)) }

    val plan = MergePlan(
        upsertCards = upserts,
        deleteCardIds = deleteIds,
        insertLogs = newLogs,
        upsertTombs = tombs.map { (id, at) -> TombDto(id, at) },
    )
    return MergeResult(plan, MergeStats(newCards, updatedCards, deleteIds.size, newLogs.size))
}
