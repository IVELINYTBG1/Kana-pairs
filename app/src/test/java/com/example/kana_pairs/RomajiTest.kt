package com.example.kana_pairs

import com.example.kana_pairs.domain.Romaji
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RomajiTest {

    @Test
    fun `basic hiragana conversion`() {
        assertEquals("ありがとう", Romaji.toKana("arigatou", katakana = false))
        assertEquals("さかな", Romaji.toKana("sakana", katakana = false))
        assertEquals("きょう", Romaji.toKana("kyou", katakana = false))
    }

    @Test
    fun `n before consonant and at the end`() {
        // Mechanical conversion: the は-particle spelling exception is out of scope.
        assertEquals("こんにちわ", Romaji.toKana("konnichiwa", katakana = false))
        assertEquals("ほん", Romaji.toKana("hon", katakana = false))
        assertEquals("おんな", Romaji.toKana("onna", katakana = false))
        assertEquals("しんぶん", Romaji.toKana("shinbun", katakana = false))
        assertEquals("きんえん", Romaji.toKana("kin'en", katakana = false))
    }

    @Test
    fun `double consonants become sokuon`() {
        assertEquals("がっこう", Romaji.toKana("gakkou", katakana = false))
        assertEquals("まっちゃ", Romaji.toKana("matcha", katakana = false))
        assertEquals("きって", Romaji.toKana("kitte", katakana = false))
    }

    @Test
    fun `katakana mode collapses long vowels`() {
        assertEquals("コーヒー", Romaji.toKana("koohii", katakana = true))
        assertEquals("スマートフォン", Romaji.toKana("sumaatofon", katakana = true))
        assertEquals("グーグル", Romaji.toKana("guuguru", katakana = true))
        assertEquals("メール", Romaji.toKana("me-ru", katakana = true))
        assertEquals("ワイファイ", Romaji.toKana("waifai", katakana = true))
    }

    @Test
    fun `hiragana mode keeps vowels spelled out`() {
        assertEquals("おおきい", Romaji.toKana("ookii", katakana = false))
    }

    @Test
    fun `kana to romaji round trips`() {
        assertEquals("arigatou", Romaji.toRomaji("ありがとう"))
        assertEquals("gakkou", Romaji.toRomaji("がっこう"))
        assertEquals("kyou", Romaji.toRomaji("きょう"))
        assertEquals("tesuto", Romaji.toRomaji("テスト"))
        assertEquals("kuraudo", Romaji.toRomaji("クラウド"))
        assertEquals("sumaatofon", Romaji.toRomaji("スマートフォン"))
        assertEquals("matcha", Romaji.toRomaji("まっちゃ"))
        assertEquals("kin'en", Romaji.toRomaji("きんえん"))
        assertEquals("shinbun", Romaji.toRomaji("しんぶん"))
    }

    @Test
    fun `kana detection`() {
        assertTrue(Romaji.containsKana("ありがとう"))
        assertTrue(Romaji.containsKana("テスト"))
        assertTrue(Romaji.containsKana("ーー"))
        assertFalse(Romaji.containsKana("arigatou"))
        assertFalse(Romaji.containsKana("hello world"))
    }

    @Test
    fun `unknown characters pass through`() {
        assertEquals("あq", Romaji.toKana("aq", katakana = false))
        assertEquals("a?", Romaji.toRomaji("あ?"))
    }

    @Test
    fun `spaces are dropped in kana output`() {
        assertEquals("ありがとうございます", Romaji.toKana("arigatou gozaimasu", katakana = false))
    }
}
