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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.example.kana_pairs.domain.CardDto
import com.example.kana_pairs.domain.CardType
import com.example.kana_pairs.domain.Rating
import com.example.kana_pairs.domain.SYNC_DEFAULT_PORT
import com.example.kana_pairs.domain.Scheduler
import com.example.kana_pairs.domain.SchedState
import com.example.kana_pairs.domain.Script
import com.example.kana_pairs.domain.SyncServer
import com.example.kana_pairs.domain.dayIndexOf
import com.example.kana_pairs.domain.localIpv4
import com.example.kana_pairs.domain.planMerge
import com.example.kana_pairs.domain.snapshotFromJson
import com.example.kana_pairs.domain.syncExchange
import com.example.kana_pairs.domain.toJson
import java.net.InetAddress
import java.nio.file.Paths
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val Bg = Color(0xFF0D1117)
private val CardBg = Color(0xFF151B23)
private val Outline = Color(0xFF262D36)
private val Dim = Color(0xFF9BA4AF)
private val Green = Color(0xFF58CC02)
private val Blue = Color(0xFF1CB0F6)
private val Red = Color(0xFFFF4B4B)
private val Orange = Color(0xFFFF9600)
private val Yellow = Color(0xFFFFC800)

private val deviceName: String = runCatching { InetAddress.getLocalHost().hostName }.getOrNull() ?: "Linux"

fun main() {
    val home = System.getProperty("user.home")
    val store = Store(Paths.get(home, ".local", "share", "kana-pairs", "kana.db"))
    application {
        Window(
            onCloseRequest = ::exitApplication,
            state = rememberWindowState(width = 440.dp, height = 780.dp),
            title = "Kana Pairs",
        ) {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Green,
                    background = Bg,
                    surface = CardBg,
                    onBackground = Color(0xFFE6EDF3),
                    onSurface = Color(0xFFE6EDF3),
                ),
            ) {
                Surface(Modifier.fillMaxSize(), color = Bg) { App(store) }
            }
        }
    }
}

@Composable
private fun App(store: Store) {
    var studying by remember { mutableStateOf(false) }
    if (studying) {
        StudyScreen(store, onExit = { studying = false })
    } else {
        HomeScreen(store, onStudy = { studying = true })
    }
}

@Composable
private fun HomeScreen(store: Store, onStudy: () -> Unit) {
    var refresh by remember { mutableStateOf(0) }
    val now = System.currentTimeMillis()
    val today = dayIndexOf(now)
    val (newC, learnC, reviewC) = remember(refresh) { store.dueCounts(now, 20) }
    val streak = remember(refresh) { store.streak(today) }
    val xpToday = remember(refresh) { store.xpOn(today) }
    val due = newC + learnC + reviewC

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("かな Kana Pairs", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold)

        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🔥", fontSize = 34.sp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        if (streak == 0) "Start a streak" else "$streak day streak",
                        fontSize = 19.sp, fontWeight = FontWeight.ExtraBold,
                    )
                    Text("today: $xpToday XP", fontSize = 13.sp, color = Dim)
                }
                Text("⚡ $xpToday", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Yellow)
            }
        }

        Panel {
            if (due > 0) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    CountBlock(newC, "new", Blue)
                    CountBlock(learnC, "learning", Red)
                    CountBlock(reviewC, "review", Green)
                }
                Spacer(Modifier.height(14.dp))
                BigButton("STUDY", Green) { onStudy() }
            } else {
                Text(
                    "🌸  All caught up!",
                    fontSize = 18.sp, fontWeight = FontWeight.ExtraBold,
                    modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
                )
            }
        }

        SyncPanel(store, onSynced = { refresh++ })

        Text(
            "Synced with your phone, watch and TV over Wi-Fi — no account needed.",
            fontSize = 12.sp, color = Dim,
            modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SyncPanel(store: Store, onSynced: () -> Unit) {
    val scope = rememberCoroutineScope()
    var serving by remember { mutableStateOf(false) }
    var port by remember { mutableStateOf(SYNC_DEFAULT_PORT) }
    var address by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("") }
    val server = remember {
        SyncServer { remoteJson ->
            val remote = snapshotFromJson(remoteJson)
            val local = store.snapshot(deviceName)
            val result = planMerge(local, remote)
            store.apply(result.plan)
            status = "← ${remote.device}: ${result.stats}"
            onSynced()
            local.toJson()
        }
    }

    Panel {
        Text("Sync", fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (serving) "Listening on ${localIpv4() ?: "?"}:$port" else "Let other devices connect to this PC",
                    fontSize = 13.sp,
                    color = if (serving) Green else Dim,
                    fontFamily = if (serving) FontFamily.Monospace else null,
                )
            }
            Switch(checked = serving, onCheckedChange = { enabled ->
                if (enabled) {
                    port = server.start()
                    serving = true
                } else {
                    server.stop()
                    serving = false
                }
            })
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = address,
                onValueChange = { address = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("phone ip, e.g. 192.168.1.23:$SYNC_DEFAULT_PORT") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
            )
            Spacer(Modifier.width(10.dp))
            Box(
                Modifier.clip(RoundedCornerShape(10.dp)).background(Blue)
                    .clickable(enabled = address.isNotBlank()) {
                        val host = address.substringBefore(':').trim()
                        val p = address.substringAfter(':', "").trim().toIntOrNull() ?: SYNC_DEFAULT_PORT
                        status = "syncing…"
                        scope.launch {
                            status = try {
                                val stats = withContext(Dispatchers.IO) {
                                    val local = store.snapshot(deviceName)
                                    val remote = snapshotFromJson(syncExchange(host, p, local.toJson()))
                                    val result = planMerge(local, remote)
                                    store.apply(result.plan)
                                    result.stats
                                }
                                onSynced()
                                "→ $host: $stats"
                            } catch (e: Exception) {
                                "→ $host failed: ${e.message ?: "error"}"
                            }
                        }
                    }
                    .padding(horizontal = 18.dp, vertical = 14.dp),
            ) {
                Text("SYNC", fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, color = Color.White)
            }
        }
        if (status.isNotEmpty()) {
            Spacer(Modifier.height(6.dp))
            Text(status, fontSize = 12.sp, fontFamily = FontFamily.Monospace, color = Dim)
        }
    }
}

@Composable
private fun StudyScreen(store: Store, onExit: () -> Unit) {
    var card by remember { mutableStateOf<CardDto?>(null) }
    var revealed by remember { mutableStateOf(false) }
    var xp by remember { mutableStateOf(0) }
    var loaded by remember { mutableStateOf(false) }

    fun advance() {
        val now = System.currentTimeMillis()
        val (newAllowed, _, _) = store.dueCounts(now, 20)
        card = store.nextCard(now, allowNew = newAllowed > 0)
        revealed = false
        loaded = true
    }
    if (!loaded) advance()

    val c = card
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "✕",
                fontSize = 20.sp, color = Dim,
                modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { onExit() }.padding(8.dp),
            )
            Spacer(Modifier.weight(1f))
            Text("⚡ $xp", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Yellow)
        }

        if (c == null) {
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("🎉", fontSize = 56.sp)
                Text("Session complete!", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text("+$xp XP", fontSize = 14.sp, color = Dim)
                Spacer(Modifier.height(16.dp))
                BigButton("CONTINUE", Green) { onExit() }
            }
            return
        }

        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(vertical = 14.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(CardBg)
                .clickable { revealed = true }
                .padding(20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                c.front,
                fontSize = if (c.type == CardType.KANA) 84.sp else 36.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
            )
            if (revealed) {
                Spacer(Modifier.height(14.dp))
                Text(c.romaji, fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = Green)
                Spacer(Modifier.height(6.dp))
                if (c.type == CardType.KANA) {
                    Text(c.pair, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (c.script == Script.HIRAGANA) "katakana pair" else "hiragana pair",
                        fontSize = 12.sp, color = Dim,
                    )
                } else {
                    Text(c.meaning, fontSize = 18.sp, color = Dim, textAlign = TextAlign.Center)
                }
            } else {
                Spacer(Modifier.height(10.dp))
                Text("click to reveal", fontSize = 12.sp, color = Dim)
            }
        }

        if (!revealed) {
            BigButton("SHOW ANSWER", Blue) { revealed = true }
        } else {
            val sched = SchedState(c.state, c.step, c.ease, c.ivl, c.due, c.lapses, c.reps)
            val now = System.currentTimeMillis()
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RatingButton("AGAIN", Red, Scheduler.previewLabel(sched, Rating.AGAIN, now), Modifier.weight(1f)) {
                    xp += 2; store.answer(c, Rating.AGAIN); advance()
                }
                RatingButton("HARD", Orange, Scheduler.previewLabel(sched, Rating.HARD, now), Modifier.weight(1f)) {
                    xp += 5; store.answer(c, Rating.HARD); advance()
                }
                RatingButton("GOOD", Green, Scheduler.previewLabel(sched, Rating.GOOD, now), Modifier.weight(1f)) {
                    xp += 10; store.answer(c, Rating.GOOD); advance()
                }
                RatingButton("EASY", Blue, Scheduler.previewLabel(sched, Rating.EASY, now), Modifier.weight(1f)) {
                    xp += 10; store.answer(c, Rating.EASY); advance()
                }
            }
        }
    }
}

@Composable
private fun Panel(content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(CardBg)
            .padding(16.dp),
        content = content,
    )
}

@Composable
private fun CountBlock(n: Int, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$n", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = color)
        Text(label, fontSize = 12.sp, color = Dim)
    }
}

@Composable
private fun BigButton(text: String, color: Color, onClick: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(color)
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.sp, color = Color.White)
    }
}

@Composable
private fun RatingButton(
    text: String,
    color: Color,
    sub: String?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Column(
        modifier
            .clip(RoundedCornerShape(14.dp))
            .background(color)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, fontWeight = FontWeight.ExtraBold, fontSize = 13.sp, letterSpacing = 1.sp, color = Color.White)
        if (sub != null) Text(sub, fontSize = 11.sp, color = Color.White.copy(alpha = 0.9f))
    }
}
