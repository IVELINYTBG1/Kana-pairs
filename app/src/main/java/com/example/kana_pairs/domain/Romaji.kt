package com.example.kana_pairs.domain

/**
 * Offline romaji ⇄ kana transliteration, IME-flavoured:
 *  - Hepburn plus common kunrei/IME alternates (si, ti, tu, hu, x-/l- smalls…)
 *  - doubled consonants → っ ("gakkou"), including Hepburn "tch" ("matcha")
 *  - smart ん: "n" before consonant/end, "n'" or "nn" forced ("onna" still works)
 *  - katakana mode turns repeated vowels and "-" into ー ("koohii" → コーヒー)
 */
object Romaji {

    // Primary (Hepburn) spellings must come first: the reverse map keeps the
    // first spelling it sees for each kana.
    private val syllables: List<Pair<String, String>> = listOf(
        // yōon
        "kya" to "きゃ", "kyu" to "きゅ", "kyo" to "きょ",
        "gya" to "ぎゃ", "gyu" to "ぎゅ", "gyo" to "ぎょ",
        "sha" to "しゃ", "shu" to "しゅ", "sho" to "しょ",
        "ja" to "じゃ", "ju" to "じゅ", "jo" to "じょ",
        "cha" to "ちゃ", "chu" to "ちゅ", "cho" to "ちょ",
        "nya" to "にゃ", "nyu" to "にゅ", "nyo" to "にょ",
        "hya" to "ひゃ", "hyu" to "ひゅ", "hyo" to "ひょ",
        "bya" to "びゃ", "byu" to "びゅ", "byo" to "びょ",
        "pya" to "ぴゃ", "pyu" to "ぴゅ", "pyo" to "ぴょ",
        "mya" to "みゃ", "myu" to "みゅ", "myo" to "みょ",
        "rya" to "りゃ", "ryu" to "りゅ", "ryo" to "りょ",
        // foreign combos (katakana loanwords)
        "fa" to "ふぁ", "fi" to "ふぃ", "fe" to "ふぇ", "fo" to "ふぉ",
        "va" to "ゔぁ", "vi" to "ゔぃ", "vu" to "ゔ", "ve" to "ゔぇ", "vo" to "ゔぉ",
        "wi" to "うぃ", "we" to "うぇ",
        "she" to "しぇ", "che" to "ちぇ", "je" to "じぇ",
        "thi" to "てぃ", "dhi" to "でぃ",
        // basic syllabary
        "a" to "あ", "i" to "い", "u" to "う", "e" to "え", "o" to "お",
        "ka" to "か", "ki" to "き", "ku" to "く", "ke" to "け", "ko" to "こ",
        "ga" to "が", "gi" to "ぎ", "gu" to "ぐ", "ge" to "げ", "go" to "ご",
        "sa" to "さ", "shi" to "し", "su" to "す", "se" to "せ", "so" to "そ",
        "za" to "ざ", "ji" to "じ", "zu" to "ず", "ze" to "ぜ", "zo" to "ぞ",
        "ta" to "た", "chi" to "ち", "tsu" to "つ", "te" to "て", "to" to "と",
        "da" to "だ", "de" to "で", "do" to "ど",
        "na" to "な", "ni" to "に", "nu" to "ぬ", "ne" to "ね", "no" to "の",
        "ha" to "は", "hi" to "ひ", "fu" to "ふ", "he" to "へ", "ho" to "ほ",
        "ba" to "ば", "bi" to "び", "bu" to "ぶ", "be" to "べ", "bo" to "ぼ",
        "pa" to "ぱ", "pi" to "ぴ", "pu" to "ぷ", "pe" to "ぺ", "po" to "ぽ",
        "ma" to "ま", "mi" to "み", "mu" to "む", "me" to "め", "mo" to "も",
        "ya" to "や", "yu" to "ゆ", "yo" to "よ",
        "ra" to "ら", "ri" to "り", "ru" to "る", "re" to "れ", "ro" to "ろ",
        "wa" to "わ", "wo" to "を",
        // kunrei / IME alternates
        "si" to "し", "ti" to "ち", "tu" to "つ", "hu" to "ふ", "zi" to "じ",
        "di" to "ぢ", "du" to "づ",
        "sya" to "しゃ", "syu" to "しゅ", "syo" to "しょ",
        "tya" to "ちゃ", "tyu" to "ちゅ", "tyo" to "ちょ",
        "zya" to "じゃ", "zyu" to "じゅ", "zyo" to "じょ",
        "jya" to "じゃ", "jyu" to "じゅ", "jyo" to "じょ",
        // small kana, IME style
        "xtsu" to "っ", "xtu" to "っ", "ltu" to "っ",
        "xya" to "ゃ", "xyu" to "ゅ", "xyo" to "ょ",
        "xa" to "ぁ", "xi" to "ぃ", "xu" to "ぅ", "xe" to "ぇ", "xo" to "ぉ",
        "la" to "ぁ", "li" to "ぃ", "lu" to "ぅ", "le" to "ぇ", "lo" to "ぉ",
    )

    private val maxKeyLength = syllables.maxOf { it.first.length }

    private val romajiToKana: Map<String, String> = syllables.toMap()

    private val kanaToRomaji: Map<String, String> = buildMap {
        for ((r, h) in syllables) {
            putIfAbsent(h, r)
            putIfAbsent(hiraToKata(h), r)
        }
    }

    private const val VOWELS = "aiueo"
    private const val CONSONANTS = "bcdfghjklmpqrstvwxyz"

    fun hiraToKata(s: String): String = buildString {
        for (ch in s) append(if (ch in 'ぁ'..'ゖ') ch + 0x60 else ch)
    }

    fun containsKana(s: String): Boolean = s.any {
        it in 'ぁ'..'ゖ' || it in 'ァ'..'ヺ' || it == 'ー'
    }

    /** Romaji → kana. In katakana mode, repeated vowels and '-' become ー. */
    fun toKana(input: String, katakana: Boolean): String {
        val s = input.trim().lowercase()
        val out = StringBuilder()
        var lastVowel: Char? = null
        var i = 0

        fun append(hira: String, vowel: Char?) {
            out.append(if (katakana) hiraToKata(hira) else hira)
            lastVowel = vowel
        }

        while (i < s.length) {
            val ch = s[i]
            when {
                ch == ' ' -> i++

                ch == '-' -> {
                    out.append('ー')
                    i++
                }

                // ん: "n" before a consonant or at the end; "n'" forced.
                // "onna" keeps its second n for な; a terminal/pre-consonant "nn" collapses.
                ch == 'n' && (i + 1 >= s.length || s[i + 1] !in VOWELS + "y") -> {
                    val next = s.getOrNull(i + 1)
                    append("ん", null)
                    i += when {
                        next == '\'' -> 2
                        next == 'n' && (i + 2 >= s.length || s[i + 2] !in VOWELS + "y") -> 2
                        else -> 1
                    }
                }

                // Hepburn "tch" → っち
                ch == 't' && s.startsWith("ch", i + 1) -> {
                    append("っ", lastVowel)
                    i++
                }

                // doubled consonant → っ
                ch in CONSONANTS && i + 1 < s.length && s[i + 1] == ch -> {
                    append("っ", lastVowel)
                    i++
                }

                else -> {
                    var matched = false
                    for (len in minOf(maxKeyLength, s.length - i) downTo 1) {
                        val key = s.substring(i, i + len)
                        val kana = romajiToKana[key]
                        if (kana != null) {
                            val vowel = key.last().takeIf { it in VOWELS }
                            if (katakana && len == 1 && vowel != null && vowel == lastVowel) {
                                out.append('ー')
                            } else {
                                append(kana, vowel)
                            }
                            i += len
                            matched = true
                            break
                        }
                    }
                    if (!matched) {
                        out.append(ch)
                        lastVowel = null
                        i++
                    }
                }
            }
        }
        return out.toString()
    }

    /** Kana → Hepburn-ish romaji. Unknown characters pass through. */
    fun toRomaji(input: String): String {
        val s = input.trim()
        val out = StringBuilder()
        var i = 0
        var pendingSokuon = false

        fun resolveAt(pos: Int): Pair<String, Int>? {
            for (len in minOf(2, s.length - pos) downTo 1) {
                kanaToRomaji[s.substring(pos, pos + len)]?.let { return it to len }
            }
            return null
        }

        while (i < s.length) {
            val ch = s[i]
            when {
                ch == 'っ' || ch == 'ッ' -> {
                    pendingSokuon = true
                    i++
                }

                ch == 'ん' || ch == 'ン' -> {
                    pendingSokuon = false
                    out.append('n')
                    // n before a vowel or y is ambiguous: Hepburn disambiguates with '
                    val next = resolveAt(i + 1)?.first
                    if (next != null && next.first() in VOWELS + "y") out.append('\'')
                    i++
                }

                ch == 'ー' -> {
                    pendingSokuon = false
                    val prev = out.lastOrNull { it in VOWELS }
                    out.append(prev ?: '-')
                    i++
                }

                else -> {
                    val match = resolveAt(i)
                    if (match != null) {
                        val (romaji, len) = match
                        if (pendingSokuon && romaji.first() in CONSONANTS) {
                            // Hepburn: っち is "tchi", everything else doubles
                            out.append(if (romaji.startsWith("ch")) 't' else romaji.first())
                        }
                        pendingSokuon = false
                        out.append(romaji)
                        i += len
                    } else {
                        pendingSokuon = false
                        out.append(ch)
                        i++
                    }
                }
            }
        }
        return out.toString()
    }
}
