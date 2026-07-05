package com.example.kana_pairs.wear

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kana_pairs.data.Card
import com.example.kana_pairs.data.KanaDao
import com.example.kana_pairs.data.ReviewLog
import com.example.kana_pairs.data.RoomSyncStore
import com.example.kana_pairs.data.applySched
import com.example.kana_pairs.data.sched
import com.example.kana_pairs.domain.CardState
import com.example.kana_pairs.domain.CardType
import com.example.kana_pairs.domain.Rating
import com.example.kana_pairs.domain.Scheduler
import com.example.kana_pairs.domain.currentStreak
import com.example.kana_pairs.domain.dayIndexOf
import com.example.kana_pairs.domain.localIpv4
import com.example.kana_pairs.domain.planMerge
import com.example.kana_pairs.domain.snapshotFromJson
import com.example.kana_pairs.domain.syncExchange
import com.example.kana_pairs.domain.toJson
import com.example.kana_pairs.domain.xpFor
import com.example.kana_pairs.domain.SyncServer
import com.example.kana_pairs.sync.NsdHelper
import com.example.kana_pairs.sync.Peer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext

private val Bg = Color(0xFF000000)
private val Surface = Color(0xFF1C2128)
private val TextCol = Color(0xFFE6EDF3)
private val Dim = Color(0xFF9BA4AF)
private val Green = Color(0xFF58CC02)
private val Blue = Color(0xFF1CB0F6)
private val Red = Color(0xFFFF4B4B)
private val Orange = Color(0xFFFF9600)
private val Yellow = Color(0xFFFFC800)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val app = application as WearApp
        setContent { WearRoot(app) }
    }
}

private enum class Screen { HOME, STUDY, SYNC }

@Composable
private fun WearRoot(app: WearApp) {
    var screen by remember { mutableStateOf(Screen.HOME) }
    Box(Modifier.fillMaxSize().background(Bg)) {
        when (screen) {
            Screen.HOME -> WearHome(app, onStudy = { screen = Screen.STUDY }, onSync = { screen = Screen.SYNC })
            Screen.STUDY -> {
                BackHandler { screen = Screen.HOME }
                WearStudy(app, onDone = { screen = Screen.HOME })
            }
            Screen.SYNC -> {
                BackHandler { screen = Screen.HOME }
                WearSync(app)
            }
        }
    }
}

@Composable
private fun WearHome(app: WearApp, onStudy: () -> Unit, onSync: () -> Unit) {
    var due by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        val now = System.currentTimeMillis()
        val today = dayIndexOf(now)
        val newAllowed = minOf(app.dao.newCount(), (20 - app.dao.introducedOn(today)).coerceAtLeast(0))
        due = app.dao.learningCount(now) + app.dao.reviewCount(now) + newAllowed
        streak = currentStreak(app.dao.reviewDays(), today)
    }
    Column(
        Modifier.fillMaxSize().padding(horizontal = 26.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text("🔥 $streak", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Yellow)
        Text(if (due > 0) "$due due" else "all done 🌸", fontSize = 13.sp, color = Dim)
        Spacer(Modifier.height(10.dp))
        WearButton("STUDY", Green, enabled = due > 0, onClick = onStudy)
        Spacer(Modifier.height(6.dp))
        WearButton("SYNC", Blue, onClick = onSync)
    }
}

@Composable
private fun WearButton(
    text: String,
    color: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    small: Boolean = false,
    onClick: () -> Unit,
) {
    Box(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (enabled) color else Surface)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = if (small) 7.dp else 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            fontSize = if (small) 11.sp else 13.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.sp,
            color = if (enabled) Color.White else Dim,
        )
    }
}

/** Compact Anki session for the wrist. */
private class WearSession(private val dao: KanaDao, private val scope: CoroutineScope) {
    var card by mutableStateOf<Card?>(null)
    var revealed by mutableStateOf(false)
    var finished by mutableStateOf(false)
    var xp by mutableIntStateOf(0)
    private var newAllowance = 0

    fun start() = scope.launch {
        newAllowance = (20 - dao.introducedOn(dayIndexOf(System.currentTimeMillis()))).coerceAtLeast(0)
        advance()
    }

    private suspend fun advance() {
        val now = System.currentTimeMillis()
        val next = dao.nextLearning(now)
            ?: dao.nextReview(now)
            ?: (if (newAllowance > 0) dao.nextNew() else null)
            ?: dao.nextLearning(now + Scheduler.LEARN_AHEAD_MS)
        card = next
        revealed = false
        if (next == null) finished = true
    }

    fun answer(rating: Rating) {
        val c = card ?: return
        scope.launch {
            val now = System.currentTimeMillis()
            val today = dayIndexOf(now)
            val next = Scheduler.answer(c.sched(), rating, now)
            var updated = c.applySched(next).copy(modifiedAt = now)
            if (c.state == CardState.NEW) {
                updated = updated.copy(firstReviewDay = today)
                newAllowance = (newAllowance - 1).coerceAtLeast(0)
            }
            if (next.leech && !c.suspended) updated = updated.copy(suspended = true)
            dao.insertLog(
                ReviewLog(
                    cardId = c.id, ts = now, dayIdx = today, rating = rating.value,
                    xp = xpFor(rating), stateAfter = next.state, ivlAfter = next.ivlDays,
                ),
            )
            dao.updateCard(updated)
            xp += xpFor(rating)
            advance()
        }
    }
}

@Composable
private fun WearStudy(app: WearApp, onDone: () -> Unit) {
    val session = remember { WearSession(app.dao, app.scope) }
    LaunchedEffect(Unit) { session.start() }

    if (session.finished) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text("🎉 +${session.xp} XP", fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, color = TextCol)
            Spacer(Modifier.height(10.dp))
            WearButton("DONE", Green, onClick = onDone)
        }
        return
    }

    val card = session.card ?: return
    Column(
        Modifier
            .fillMaxSize()
            .clickable { session.revealed = true }
            .padding(horizontal = 18.dp, vertical = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            card.front,
            fontSize = if (card.type == CardType.KANA) 44.sp else 22.sp,
            fontWeight = FontWeight.Bold,
            color = TextCol,
            textAlign = TextAlign.Center,
        )
        if (session.revealed) {
            Spacer(Modifier.height(4.dp))
            Text(card.romaji, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Green)
            Text(
                if (card.type == CardType.KANA) card.pair else card.meaning,
                fontSize = 13.sp,
                color = Dim,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                RatingButton("✕", Red, Modifier.weight(1f)) { session.answer(Rating.AGAIN) }
                RatingButton("△", Orange, Modifier.weight(1f)) { session.answer(Rating.HARD) }
                RatingButton("○", Green, Modifier.weight(1f)) { session.answer(Rating.GOOD) }
                RatingButton("◎", Blue, Modifier.weight(1f)) { session.answer(Rating.EASY) }
            }
        } else {
            Spacer(Modifier.height(6.dp))
            Text("tap to reveal", fontSize = 11.sp, color = Dim)
        }
    }
}

@Composable
private fun RatingButton(glyph: String, color: Color, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(glyph, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
    }
}

@Composable
private fun WearSync(app: WearApp) {
    val store = remember { RoomSyncStore(app.dao, "Watch ${Build.MODEL ?: ""}".trim()) }
    val nsd = remember { NsdHelper(app) }
    var status by remember { mutableStateOf("") }
    var serving by remember { mutableStateOf(false) }
    var port by remember { mutableIntStateOf(0) }
    val peers = remember { mutableStateListOf<Peer>() }
    val server = remember {
        SyncServer { remoteJson ->
            runBlocking {
                val remote = snapshotFromJson(remoteJson)
                val local = store.snapshot()
                val result = planMerge(local, remote)
                store.apply(result.plan)
                status = "← ${result.stats}"
                local.toJson()
            }
        }
    }

    DisposableEffect(Unit) {
        nsd.discover { peer -> if (peers.none { it.host == peer.host && it.port == peer.port }) peers.add(peer) }
        onDispose {
            nsd.stopAll()
            server.stop()
        }
    }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Sync", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = TextCol)
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Visible", fontSize = 12.sp, color = Dim, modifier = Modifier.weight(1f))
            Switch(
                checked = serving,
                onCheckedChange = { enabled ->
                    if (enabled) {
                        port = server.start()
                        nsd.register("Watch", port)
                        serving = true
                        status = "${localIpv4() ?: "?"}:$port"
                    } else {
                        nsd.unregister()
                        server.stop()
                        serving = false
                        status = ""
                    }
                },
            )
        }
        Spacer(Modifier.height(6.dp))
        if (peers.isEmpty()) {
            Text("searching…", fontSize = 11.sp, color = Dim)
        }
        peers.forEach { peer ->
            Spacer(Modifier.height(4.dp))
            WearButton(peer.name.take(16).uppercase(), Blue, small = true) {
                status = "syncing…"
                app.scope.launch {
                    status = try {
                        val stats = withContext(Dispatchers.IO) {
                            val local = store.snapshot()
                            val remote = snapshotFromJson(syncExchange(peer.host, peer.port, local.toJson()))
                            val result = planMerge(local, remote)
                            store.apply(result.plan)
                            result.stats
                        }
                        "→ $stats"
                    } catch (e: Exception) {
                        "failed: ${e.message ?: "error"}"
                    }
                }
            }
        }
        if (status.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(status, fontSize = 10.sp, color = Dim, textAlign = TextAlign.Center)
        }
    }
}
