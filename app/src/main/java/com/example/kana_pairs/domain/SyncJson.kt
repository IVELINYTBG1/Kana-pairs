package com.example.kana_pairs.domain

import org.json.JSONArray
import org.json.JSONObject

/** JSON wire format for [Snapshot]. org.json ships with Android; desktop adds the tiny artifact. */

fun Snapshot.toJson(): String {
    val root = JSONObject()
    root.put("v", SYNC_VERSION)
    root.put("device", device)
    root.put("cards", JSONArray().also { arr ->
        for (c in cards) arr.put(
            JSONObject()
                .put("id", c.id).put("type", c.type).put("script", c.script)
                .put("front", c.front).put("pair", c.pair).put("romaji", c.romaji)
                .put("meaning", c.meaning).put("category", c.category).put("ord", c.ord)
                .put("state", c.state).put("step", c.step).put("ease", c.ease)
                .put("ivl", c.ivl).put("due", c.due).put("lapses", c.lapses)
                .put("reps", c.reps).put("suspended", c.suspended)
                .put("firstReviewDay", c.firstReviewDay).put("modifiedAt", c.modifiedAt),
        )
    })
    root.put("logs", JSONArray().also { arr ->
        for (l in logs) arr.put(
            JSONObject()
                .put("cardId", l.cardId).put("ts", l.ts).put("dayIdx", l.dayIdx)
                .put("rating", l.rating).put("xp", l.xp)
                .put("stateAfter", l.stateAfter).put("ivlAfter", l.ivlAfter),
        )
    })
    root.put("tombs", JSONArray().also { arr ->
        for (t in tombs) arr.put(JSONObject().put("cardId", t.cardId).put("deletedAt", t.deletedAt))
    })
    return root.toString()
}

fun snapshotFromJson(json: String): Snapshot {
    val root = JSONObject(json)
    require(root.getInt("v") == SYNC_VERSION) { "Incompatible sync version ${root.optInt("v")}" }
    val cards = ArrayList<CardDto>()
    val cardsArr = root.getJSONArray("cards")
    for (i in 0 until cardsArr.length()) {
        val o = cardsArr.getJSONObject(i)
        cards.add(
            CardDto(
                id = o.getInt("id"), type = o.getInt("type"), script = o.getInt("script"),
                front = o.getString("front"), pair = o.getString("pair"),
                romaji = o.getString("romaji"), meaning = o.getString("meaning"),
                category = o.getInt("category"), ord = o.getInt("ord"),
                state = o.getInt("state"), step = o.getInt("step"),
                ease = o.getDouble("ease"), ivl = o.getDouble("ivl"), due = o.getLong("due"),
                lapses = o.getInt("lapses"), reps = o.getInt("reps"),
                suspended = o.getBoolean("suspended"),
                firstReviewDay = o.getLong("firstReviewDay"), modifiedAt = o.getLong("modifiedAt"),
            ),
        )
    }
    val logs = ArrayList<LogDto>()
    val logsArr = root.getJSONArray("logs")
    for (i in 0 until logsArr.length()) {
        val o = logsArr.getJSONObject(i)
        logs.add(
            LogDto(
                cardId = o.getInt("cardId"), ts = o.getLong("ts"), dayIdx = o.getLong("dayIdx"),
                rating = o.getInt("rating"), xp = o.getInt("xp"),
                stateAfter = o.getInt("stateAfter"), ivlAfter = o.getDouble("ivlAfter"),
            ),
        )
    }
    val tombs = ArrayList<TombDto>()
    val tombsArr = root.getJSONArray("tombs")
    for (i in 0 until tombsArr.length()) {
        val o = tombsArr.getJSONObject(i)
        tombs.add(TombDto(o.getInt("cardId"), o.getLong("deletedAt")))
    }
    return Snapshot(root.optString("device", "?"), cards, logs, tombs)
}
