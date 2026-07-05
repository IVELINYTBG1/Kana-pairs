package com.example.kana_pairs.domain

/**
 * Everything the app ships with: the full kana syllabary in hiragana/katakana
 * pairs, plus essential everyday Japanese and tech/Android vocabulary
 * (mostly katakana loanwords — perfect katakana reading practice).
 *
 * Each kana sound produces TWO cards: one fronted by the hiragana glyph and
 * one by the katakana glyph; the back always shows the romaji and the partner
 * glyph, so the pair is learned together.
 *
 * Lives in the pure domain layer (as [CardDto]s) so the Android, Wear and
 * desktop apps all seed from the same data.
 */
object SeedData {

    private data class K(val h: String, val k: String, val r: String)
    private data class W(val jp: String, val r: String, val en: String)

    private val basic = listOf(
        K("あ", "ア", "a"), K("い", "イ", "i"), K("う", "ウ", "u"), K("え", "エ", "e"), K("お", "オ", "o"),
        K("か", "カ", "ka"), K("き", "キ", "ki"), K("く", "ク", "ku"), K("け", "ケ", "ke"), K("こ", "コ", "ko"),
        K("さ", "サ", "sa"), K("し", "シ", "shi"), K("す", "ス", "su"), K("せ", "セ", "se"), K("そ", "ソ", "so"),
        K("た", "タ", "ta"), K("ち", "チ", "chi"), K("つ", "ツ", "tsu"), K("て", "テ", "te"), K("と", "ト", "to"),
        K("な", "ナ", "na"), K("に", "ニ", "ni"), K("ぬ", "ヌ", "nu"), K("ね", "ネ", "ne"), K("の", "ノ", "no"),
        K("は", "ハ", "ha"), K("ひ", "ヒ", "hi"), K("ふ", "フ", "fu"), K("へ", "ヘ", "he"), K("ほ", "ホ", "ho"),
        K("ま", "マ", "ma"), K("み", "ミ", "mi"), K("む", "ム", "mu"), K("め", "メ", "me"), K("も", "モ", "mo"),
        K("や", "ヤ", "ya"), K("ゆ", "ユ", "yu"), K("よ", "ヨ", "yo"),
        K("ら", "ラ", "ra"), K("り", "リ", "ri"), K("る", "ル", "ru"), K("れ", "レ", "re"), K("ろ", "ロ", "ro"),
        K("わ", "ワ", "wa"), K("を", "ヲ", "wo"), K("ん", "ン", "n"),
    )

    private val dakuten = listOf(
        K("が", "ガ", "ga"), K("ぎ", "ギ", "gi"), K("ぐ", "グ", "gu"), K("げ", "ゲ", "ge"), K("ご", "ゴ", "go"),
        K("ざ", "ザ", "za"), K("じ", "ジ", "ji"), K("ず", "ズ", "zu"), K("ぜ", "ゼ", "ze"), K("ぞ", "ゾ", "zo"),
        K("だ", "ダ", "da"), K("ぢ", "ヂ", "ji (di)"), K("づ", "ヅ", "zu (du)"), K("で", "デ", "de"), K("ど", "ド", "do"),
        K("ば", "バ", "ba"), K("び", "ビ", "bi"), K("ぶ", "ブ", "bu"), K("べ", "ベ", "be"), K("ぼ", "ボ", "bo"),
        K("ぱ", "パ", "pa"), K("ぴ", "ピ", "pi"), K("ぷ", "プ", "pu"), K("ぺ", "ペ", "pe"), K("ぽ", "ポ", "po"),
    )

    private val combo = listOf(
        K("きゃ", "キャ", "kya"), K("きゅ", "キュ", "kyu"), K("きょ", "キョ", "kyo"),
        K("しゃ", "シャ", "sha"), K("しゅ", "シュ", "shu"), K("しょ", "ショ", "sho"),
        K("ちゃ", "チャ", "cha"), K("ちゅ", "チュ", "chu"), K("ちょ", "チョ", "cho"),
        K("にゃ", "ニャ", "nya"), K("にゅ", "ニュ", "nyu"), K("にょ", "ニョ", "nyo"),
        K("ひゃ", "ヒャ", "hya"), K("ひゅ", "ヒュ", "hyu"), K("ひょ", "ヒョ", "hyo"),
        K("みゃ", "ミャ", "mya"), K("みゅ", "ミュ", "myu"), K("みょ", "ミョ", "myo"),
        K("りゃ", "リャ", "rya"), K("りゅ", "リュ", "ryu"), K("りょ", "リョ", "ryo"),
        K("ぎゃ", "ギャ", "gya"), K("ぎゅ", "ギュ", "gyu"), K("ぎょ", "ギョ", "gyo"),
        K("じゃ", "ジャ", "ja"), K("じゅ", "ジュ", "ju"), K("じょ", "ジョ", "jo"),
        K("びゃ", "ビャ", "bya"), K("びゅ", "ビュ", "byu"), K("びょ", "ビョ", "byo"),
        K("ぴゃ", "ピャ", "pya"), K("ぴゅ", "ピュ", "pyu"), K("ぴょ", "ピョ", "pyo"),
    )

    private val essential = listOf(
        W("こんにちは", "konnichiwa", "hello"),
        W("おはよう", "ohayou", "good morning"),
        W("こんばんは", "konbanwa", "good evening"),
        W("おやすみ", "oyasumi", "good night"),
        W("さようなら", "sayounara", "goodbye"),
        W("ありがとう", "arigatou", "thank you"),
        W("すみません", "sumimasen", "excuse me / sorry"),
        W("ごめんなさい", "gomennasai", "I'm sorry"),
        W("おねがいします", "onegaishimasu", "please"),
        W("はい", "hai", "yes"),
        W("いいえ", "iie", "no"),
        W("どうぞ", "douzo", "go ahead / here you are"),
        W("どうも", "doumo", "thanks (casual)"),
        W("わたし", "watashi", "I / me"),
        W("あなた", "anata", "you"),
        W("ひと", "hito", "person"),
        W("ともだち", "tomodachi", "friend"),
        W("せんせい", "sensei", "teacher"),
        W("なまえ", "namae", "name"),
        W("にほん", "nihon", "Japan"),
        W("にほんご", "nihongo", "Japanese (language)"),
        W("えいご", "eigo", "English (language)"),
        W("みず", "mizu", "water"),
        W("おちゃ", "ocha", "tea"),
        W("コーヒー", "koohii", "coffee"),
        W("ごはん", "gohan", "rice / meal"),
        W("たまご", "tamago", "egg"),
        W("さかな", "sakana", "fish"),
        W("にく", "niku", "meat"),
        W("やさい", "yasai", "vegetables"),
        W("くだもの", "kudamono", "fruit"),
        W("おいしい", "oishii", "delicious"),
        W("ねこ", "neko", "cat"),
        W("いぬ", "inu", "dog"),
        W("とり", "tori", "bird"),
        W("うち", "uchi", "home"),
        W("がっこう", "gakkou", "school"),
        W("しごと", "shigoto", "work / job"),
        W("くるま", "kuruma", "car"),
        W("でんしゃ", "densha", "train"),
        W("えき", "eki", "station"),
        W("みち", "michi", "road / way"),
        W("おかね", "okane", "money"),
        W("とけい", "tokei", "clock / watch"),
        W("ほん", "hon", "book"),
        W("かばん", "kaban", "bag"),
        W("くつ", "kutsu", "shoes"),
        W("きょう", "kyou", "today"),
        W("あした", "ashita", "tomorrow"),
        W("きのう", "kinou", "yesterday"),
        W("いま", "ima", "now"),
        W("あさ", "asa", "morning"),
        W("よる", "yoru", "night"),
        W("おおきい", "ookii", "big"),
        W("ちいさい", "chiisai", "small"),
        W("あたらしい", "atarashii", "new"),
        W("いい", "ii", "good"),
        W("わるい", "warui", "bad"),
        W("たのしい", "tanoshii", "fun"),
        W("かわいい", "kawaii", "cute"),
        W("すき", "suki", "to like"),
        W("ひらがな", "hiragana", "hiragana"),
    )

    private val tech = listOf(
        W("アプリ", "apuri", "app"),
        W("アンドロイド", "andoroido", "Android"),
        W("グーグル", "guuguru", "Google"),
        W("スマホ", "sumaho", "smartphone (casual)"),
        W("スマートフォン", "sumaatofon", "smartphone"),
        W("ケータイ", "keetai", "mobile phone"),
        W("タブレット", "taburetto", "tablet"),
        W("パソコン", "pasokon", "PC / computer"),
        W("コンピューター", "konpyuutaa", "computer"),
        W("キーボード", "kiiboodo", "keyboard"),
        W("マウス", "mausu", "mouse"),
        W("スクリーン", "sukuriin", "screen"),
        W("がめん", "gamen", "screen / display"),
        W("ボタン", "botan", "button"),
        W("カメラ", "kamera", "camera"),
        W("バッテリー", "batterii", "battery"),
        W("メモリ", "memori", "memory"),
        W("インターネット", "intaanetto", "internet"),
        W("ワイファイ", "waifai", "Wi-Fi"),
        W("ブルートゥース", "buruutuusu", "Bluetooth"),
        W("ネットワーク", "nettowaaku", "network"),
        W("サーバー", "saabaa", "server"),
        W("クラウド", "kuraudo", "cloud"),
        W("ウェブサイト", "webusaito", "website"),
        W("ブラウザ", "burauza", "browser"),
        W("メール", "meeru", "email"),
        W("パスワード", "pasuwaado", "password"),
        W("ログイン", "roguin", "login"),
        W("ユーザー", "yuuzaa", "user"),
        W("アカウント", "akaunto", "account"),
        W("ダウンロード", "daunroodo", "download"),
        W("アップロード", "appuroodo", "upload"),
        W("アップデート", "appudeeto", "update"),
        W("インストール", "insutooru", "install"),
        W("プログラム", "puroguramu", "program"),
        W("プログラミング", "puroguramingu", "programming"),
        W("コード", "koodo", "code"),
        W("データ", "deeta", "data"),
        W("ファイル", "fairu", "file"),
        W("フォルダ", "foruda", "folder"),
        W("エラー", "eraa", "error"),
        W("バグ", "bagu", "bug"),
        W("テスト", "tesuto", "test"),
        W("ゲーム", "geemu", "game"),
        W("ミュージック", "myuujikku", "music"),
        W("ビデオ", "bideo", "video"),
        W("ロボット", "robotto", "robot"),
        W("つうち", "tsuuchi", "notification"),
        W("せってい", "settei", "settings"),
    )

    fun cards(): List<CardDto> {
        val out = ArrayList<CardDto>(basic.size * 2 + dakuten.size * 2 + combo.size * 2 + essential.size + tech.size)
        var ord = 0

        fun addKana(list: List<K>, category: Int) {
            for (k in list) {
                out += CardDto(
                    id = ord + 1, type = CardType.KANA, script = Script.HIRAGANA,
                    front = k.h, pair = k.k, romaji = k.r, meaning = "",
                    category = category, ord = ord,
                )
                ord++
                out += CardDto(
                    id = ord + 1, type = CardType.KANA, script = Script.KATAKANA,
                    front = k.k, pair = k.h, romaji = k.r, meaning = "",
                    category = category, ord = ord,
                )
                ord++
            }
        }

        fun addWords(list: List<W>, category: Int) {
            for (w in list) {
                out += CardDto(
                    id = ord + 1, type = CardType.WORD, script = Script.MIXED,
                    front = w.jp, pair = "", romaji = w.r, meaning = w.en,
                    category = category, ord = ord,
                )
                ord++
            }
        }

        addKana(basic, Category.BASIC)
        addKana(dakuten, Category.DAKUTEN)
        addKana(combo, Category.COMBO)
        addWords(essential, Category.ESSENTIAL)
        addWords(tech, Category.TECH)
        return out
    }
}
