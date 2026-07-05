import com.example.kana_pairs.domain.CardDto
import com.example.kana_pairs.domain.CardState
import com.example.kana_pairs.domain.LogDto
import com.example.kana_pairs.domain.MergePlan
import com.example.kana_pairs.domain.Rating
import com.example.kana_pairs.domain.Scheduler
import com.example.kana_pairs.domain.SchedState
import com.example.kana_pairs.domain.SeedData
import com.example.kana_pairs.domain.Snapshot
import com.example.kana_pairs.domain.TombDto
import com.example.kana_pairs.domain.currentStreak
import com.example.kana_pairs.domain.dayIndexOf
import com.example.kana_pairs.domain.xpFor
import java.nio.file.Files
import java.nio.file.Path
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet

/**
 * SQLite persistence for the desktop app, mirroring the Android schema so the
 * same sync engine works across every platform.
 */
class Store(dbPath: Path) {

    private val conn: Connection

    init {
        Files.createDirectories(dbPath.parent)
        conn = DriverManager.getConnection("jdbc:sqlite:$dbPath")
        conn.createStatement().use { st ->
            st.executeUpdate(
                """CREATE TABLE IF NOT EXISTS cards (
                    id INTEGER PRIMARY KEY, type INTEGER NOT NULL, script INTEGER NOT NULL,
                    front TEXT NOT NULL, pair TEXT NOT NULL, romaji TEXT NOT NULL,
                    meaning TEXT NOT NULL, category INTEGER NOT NULL, ord INTEGER NOT NULL,
                    state INTEGER NOT NULL, step INTEGER NOT NULL, ease REAL NOT NULL,
                    ivl REAL NOT NULL, due INTEGER NOT NULL, lapses INTEGER NOT NULL,
                    reps INTEGER NOT NULL, suspended INTEGER NOT NULL,
                    firstReviewDay INTEGER NOT NULL, modifiedAt INTEGER NOT NULL)""",
            )
            st.executeUpdate(
                """CREATE TABLE IF NOT EXISTS revlog (
                    id INTEGER PRIMARY KEY AUTOINCREMENT, cardId INTEGER NOT NULL,
                    ts INTEGER NOT NULL, dayIdx INTEGER NOT NULL, rating INTEGER NOT NULL,
                    xp INTEGER NOT NULL, stateAfter INTEGER NOT NULL, ivlAfter REAL NOT NULL)""",
            )
            st.executeUpdate(
                "CREATE TABLE IF NOT EXISTS tombstones (cardId INTEGER PRIMARY KEY, deletedAt INTEGER NOT NULL)",
            )
        }
        val count = conn.createStatement().use { st ->
            st.executeQuery("SELECT COUNT(*) FROM cards").use { it.getInt(1) }
        }
        if (count == 0) upsertCards(SeedData.cards())
    }

    private fun ResultSet.card() = CardDto(
        id = getInt("id"), type = getInt("type"), script = getInt("script"),
        front = getString("front"), pair = getString("pair"), romaji = getString("romaji"),
        meaning = getString("meaning"), category = getInt("category"), ord = getInt("ord"),
        state = getInt("state"), step = getInt("step"), ease = getDouble("ease"),
        ivl = getDouble("ivl"), due = getLong("due"), lapses = getInt("lapses"),
        reps = getInt("reps"), suspended = getInt("suspended") != 0,
        firstReviewDay = getLong("firstReviewDay"), modifiedAt = getLong("modifiedAt"),
    )

    private fun PreparedStatement.bindCard(c: CardDto) {
        setInt(1, c.id); setInt(2, c.type); setInt(3, c.script)
        setString(4, c.front); setString(5, c.pair); setString(6, c.romaji)
        setString(7, c.meaning); setInt(8, c.category); setInt(9, c.ord)
        setInt(10, c.state); setInt(11, c.step); setDouble(12, c.ease)
        setDouble(13, c.ivl); setLong(14, c.due); setInt(15, c.lapses)
        setInt(16, c.reps); setInt(17, if (c.suspended) 1 else 0)
        setLong(18, c.firstReviewDay); setLong(19, c.modifiedAt)
    }

    @Synchronized
    fun upsertCards(cards: List<CardDto>) {
        conn.prepareStatement(
            "INSERT OR REPLACE INTO cards VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        ).use { ps ->
            for (c in cards) {
                ps.bindCard(c)
                ps.addBatch()
            }
            ps.executeBatch()
        }
    }

    @Synchronized
    fun nextCard(now: Long, allowNew: Boolean): CardDto? {
        fun query(sql: String, vararg args: Long): CardDto? =
            conn.prepareStatement(sql).use { ps ->
                args.forEachIndexed { i, a -> ps.setLong(i + 1, a) }
                ps.executeQuery().use { if (it.next()) it.card() else null }
            }
        return query("SELECT * FROM cards WHERE suspended=0 AND state IN (1,3) AND due<=? ORDER BY due LIMIT 1", now)
            ?: query("SELECT * FROM cards WHERE suspended=0 AND state=2 AND due<=? ORDER BY due LIMIT 1", now)
            ?: (if (allowNew) query("SELECT * FROM cards WHERE suspended=0 AND state=0 ORDER BY ord LIMIT 1") else null)
            ?: query(
                "SELECT * FROM cards WHERE suspended=0 AND state IN (1,3) AND due<=? ORDER BY due LIMIT 1",
                now + Scheduler.LEARN_AHEAD_MS,
            )
    }

    @Synchronized
    fun dueCounts(now: Long, newPerDay: Int): Triple<Int, Int, Int> {
        fun one(sql: String, vararg args: Long): Int =
            conn.prepareStatement(sql).use { ps ->
                args.forEachIndexed { i, a -> ps.setLong(i + 1, a) }
                ps.executeQuery().use { it.getInt(1) }
            }
        val learning = one("SELECT COUNT(*) FROM cards WHERE suspended=0 AND state IN (1,3) AND due<=?", now)
        val review = one("SELECT COUNT(*) FROM cards WHERE suspended=0 AND state=2 AND due<=?", now)
        val newAvail = one("SELECT COUNT(*) FROM cards WHERE suspended=0 AND state=0")
        val introduced = one("SELECT COUNT(*) FROM cards WHERE firstReviewDay=?", dayIndexOf(now))
        return Triple(minOf(newAvail, (newPerDay - introduced).coerceAtLeast(0)), learning, review)
    }

    @Synchronized
    fun answer(card: CardDto, rating: Rating): CardDto {
        val now = System.currentTimeMillis()
        val today = dayIndexOf(now)
        val sched = SchedState(card.state, card.step, card.ease, card.ivl, card.due, card.lapses, card.reps)
        val next = Scheduler.answer(sched, rating, now)
        var updated = card.copy(
            state = next.state, step = next.step, ease = next.ease, ivl = next.ivlDays,
            due = next.due, lapses = next.lapses, reps = next.reps, modifiedAt = now,
        )
        if (card.state == CardState.NEW) updated = updated.copy(firstReviewDay = today)
        if (next.leech && !card.suspended) updated = updated.copy(suspended = true)
        upsertCards(listOf(updated))
        conn.prepareStatement(
            "INSERT INTO revlog (cardId, ts, dayIdx, rating, xp, stateAfter, ivlAfter) VALUES (?,?,?,?,?,?,?)",
        ).use { ps ->
            ps.setInt(1, card.id); ps.setLong(2, now); ps.setLong(3, today)
            ps.setInt(4, rating.value); ps.setInt(5, xpFor(rating))
            ps.setInt(6, next.state); ps.setDouble(7, next.ivlDays)
            ps.executeUpdate()
        }
        return updated
    }

    @Synchronized
    fun streak(today: Long): Int {
        val days = ArrayList<Long>()
        conn.createStatement().use { st ->
            st.executeQuery("SELECT DISTINCT dayIdx FROM revlog ORDER BY dayIdx DESC").use { rs ->
                while (rs.next()) days.add(rs.getLong(1))
            }
        }
        return currentStreak(days, today)
    }

    @Synchronized
    fun xpOn(day: Long): Int =
        conn.prepareStatement("SELECT COALESCE(SUM(xp),0) FROM revlog WHERE dayIdx=?").use { ps ->
            ps.setLong(1, day)
            ps.executeQuery().use { it.getInt(1) }
        }

    // --- sync ---

    @Synchronized
    fun snapshot(device: String): Snapshot {
        val cards = ArrayList<CardDto>()
        conn.createStatement().use { st ->
            st.executeQuery("SELECT * FROM cards").use { rs -> while (rs.next()) cards.add(rs.card()) }
        }
        val logs = ArrayList<LogDto>()
        conn.createStatement().use { st ->
            st.executeQuery("SELECT cardId, ts, dayIdx, rating, xp, stateAfter, ivlAfter FROM revlog").use { rs ->
                while (rs.next()) logs.add(
                    LogDto(
                        rs.getInt(1), rs.getLong(2), rs.getLong(3),
                        rs.getInt(4), rs.getInt(5), rs.getInt(6), rs.getDouble(7),
                    ),
                )
            }
        }
        val tombs = ArrayList<TombDto>()
        conn.createStatement().use { st ->
            st.executeQuery("SELECT cardId, deletedAt FROM tombstones").use { rs ->
                while (rs.next()) tombs.add(TombDto(rs.getInt(1), rs.getLong(2)))
            }
        }
        return Snapshot(device, cards, logs, tombs)
    }

    @Synchronized
    fun apply(plan: MergePlan) {
        if (plan.deleteCardIds.isNotEmpty()) {
            conn.prepareStatement("DELETE FROM cards WHERE id=?").use { ps ->
                for (id in plan.deleteCardIds) {
                    ps.setInt(1, id)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
        upsertCards(plan.upsertCards)
        if (plan.insertLogs.isNotEmpty()) {
            conn.prepareStatement(
                "INSERT INTO revlog (cardId, ts, dayIdx, rating, xp, stateAfter, ivlAfter) VALUES (?,?,?,?,?,?,?)",
            ).use { ps ->
                for (l in plan.insertLogs) {
                    ps.setInt(1, l.cardId); ps.setLong(2, l.ts); ps.setLong(3, l.dayIdx)
                    ps.setInt(4, l.rating); ps.setInt(5, l.xp)
                    ps.setInt(6, l.stateAfter); ps.setDouble(7, l.ivlAfter)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
        if (plan.upsertTombs.isNotEmpty()) {
            conn.prepareStatement("INSERT OR REPLACE INTO tombstones VALUES (?,?)").use { ps ->
                for (t in plan.upsertTombs) {
                    ps.setInt(1, t.cardId)
                    ps.setLong(2, t.deletedAt)
                    ps.addBatch()
                }
                ps.executeBatch()
            }
        }
    }
}
