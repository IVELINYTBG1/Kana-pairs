package com.example.kana_pairs.data

import com.example.kana_pairs.domain.SeedData

/** The bundled collection, mapped from the shared [SeedData] into Room entities. */
object Seed {
    fun cards(): List<Card> = SeedData.cards().map { it.toCard() }
}
