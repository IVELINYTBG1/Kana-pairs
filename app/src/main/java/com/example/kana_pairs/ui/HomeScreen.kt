package com.example.kana_pairs.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.MenuBook
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.kana_pairs.AppContainer
import com.example.kana_pairs.KanaApp
import com.example.kana_pairs.domain.currentStreak
import com.example.kana_pairs.domain.dayIndexOf
import com.example.kana_pairs.domain.relativeTime
import com.example.kana_pairs.ui.theme.Duo
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val c: AppContainer) : ViewModel() {

    data class Ui(
        val newCount: Int,
        val learningCount: Int,
        val reviewCount: Int,
        val goalXp: Int,
        val xpToday: Int,
        val streak: Int,
        val studiedToday: Boolean,
        val heatmap: Map<Long, Int>,
        val totalReviews: Int,
        val seen: Int,
        val mature: Int,
        val total: Int,
        val nextDue: Long?,
        val today: Long,
        val now: Long,
    )

    private data class Counts(val newCards: Int, val learning: Int, val review: Int, val goal: Int)
    private data class Act(
        val heatmap: Map<Long, Int>, val xp: Int, val streak: Int,
        val studiedToday: Boolean, val totalReviews: Int,
    )
    private data class Totals(val seen: Int, val mature: Int, val total: Int, val nextDue: Long?)

    private val tick = MutableStateFlow(System.currentTimeMillis())

    fun refresh() {
        tick.value = System.currentTimeMillis()
    }

    val ui: StateFlow<Ui?> = tick.flatMapLatest { now ->
        val today = dayIndexOf(now)
        val counts = combine(
            c.dao.learningCountFlow(now),
            c.dao.reviewCountFlow(now),
            c.dao.newCountFlow(),
            c.dao.introducedOnFlow(today),
            c.settings.flow,
        ) { l, r, newAvail, intro, s ->
            Counts(minOf(newAvail, (s.newPerDay - intro).coerceAtLeast(0)), l, r, s.dailyGoalXp)
        }
        val act = combine(
            c.dao.heatmapFlow(),
            c.dao.xpOnFlow(today),
            c.dao.reviewDaysFlow(),
            c.dao.totalReviewsFlow(),
        ) { h, xp, days, total ->
            Act(
                h.associate { it.dayIdx to it.n }, xp,
                currentStreak(days, today), days.firstOrNull() == today, total,
            )
        }
        val totals = combine(
            c.dao.seenCountFlow(),
            c.dao.matureCountFlow(),
            c.dao.totalCountFlow(),
            c.dao.nextDueFlow(),
        ) { seen, mature, total, nextDue -> Totals(seen, mature, total, nextDue) }

        combine(counts, act, totals) { a, b, t ->
            Ui(
                a.newCards, a.learning, a.review, a.goal,
                b.xp, b.streak, b.studiedToday, b.heatmap, b.totalReviews,
                t.seen, t.mature, t.total, t.nextDue, today, now,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@Composable
fun HomeScreen(onStudy: () -> Unit, onBrowse: () -> Unit, onSettings: () -> Unit, onSync: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as KanaApp
    val vm: HomeViewModel = viewModel { HomeViewModel(app.container) }
    val ui by vm.ui.collectAsState()

    LaunchedEffect(Unit) { vm.refresh() }

    // One-time notification permission ask (Android 13+), since reminders default on.
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val settings by app.container.settings.flow.collectAsState(initial = null)
    LaunchedEffect(settings?.notifAsked) {
        val s = settings ?: return@LaunchedEffect
        if (!s.notifAsked && Build.VERSION.SDK_INT >= 33) {
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
            app.container.settings.setNotifAsked(true)
        }
    }

    val data = ui
    if (data == null) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        return
    }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("かな Kana Pairs", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = onSync) {
                Icon(Icons.Rounded.Sync, "Sync devices", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onBrowse) {
                Icon(Icons.AutoMirrored.Rounded.MenuBook, "Browse cards", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            IconButton(onClick = onSettings) {
                Icon(Icons.Rounded.Settings, "Settings", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }

        // Streak + daily XP goal
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.LocalFireDepartment,
                    contentDescription = null,
                    tint = if (data.studiedToday) Duo.Orange else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(44.dp),
                )
                Spacer(Modifier.size(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        when (data.streak) {
                            0 -> "Start a streak"
                            1 -> "1 day streak"
                            else -> "${data.streak} day streak"
                        },
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        when {
                            data.studiedToday -> "You showed up today — さすが!"
                            data.streak > 0 -> "Study today to keep it alive"
                            else -> "One session is all it takes"
                        },
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Bolt, null, tint = Duo.Yellow, modifier = Modifier.size(20.dp))
                    Text("${data.xpToday} XP", fontWeight = FontWeight.ExtraBold)
                }
            }
            Spacer(Modifier.height(12.dp))
            val goalProgress by animateFloatAsState(
                (data.xpToday.toFloat() / data.goalXp.coerceAtLeast(1)).coerceIn(0f, 1f),
                label = "goal",
            )
            FatProgressBar(goalProgress, Modifier.fillMaxWidth(), color = Duo.Yellow)
            Spacer(Modifier.height(6.dp))
            Text(
                "Daily goal: ${data.xpToday} / ${data.goalXp} XP",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Study
        SectionCard {
            val dueTotal = data.newCount + data.learningCount + data.reviewCount
            if (dueTotal > 0) {
                Row(
                    Modifier.fillMaxWidth().padding(bottom = 14.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                ) {
                    DueCount(data.newCount, "new", Duo.Blue)
                    DueCount(data.learningCount, "learning", Duo.Red)
                    DueCount(data.reviewCount, "review", Duo.Green)
                }
                ChunkyButton("STUDY", Modifier.fillMaxWidth(), onClick = onStudy)
            } else {
                Text(
                    "🌸  All caught up!",
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    if (data.nextDue != null) "Next review ${relativeTime(data.now, data.nextDue)}"
                    else "No cards scheduled",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.fillMaxWidth(),
                    textAlign = TextAlign.Center,
                )
            }
        }

        // Activity heatmap
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Activity", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Text(
                    "${data.totalReviews} reviews all time",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(12.dp))
            Heatmap(data.heatmap, data.today)
        }

        // Collection stats
        SectionCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                StatBlock("${data.total}", "cards", MaterialTheme.colorScheme.onSurface)
                StatBlock("${data.seen}", "seen", Duo.Blue)
                StatBlock("${data.mature}", "mature", Duo.Green)
            }
        }
    }
}

@Composable
private fun DueCount(n: Int, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text("$n", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = color)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun StatBlock(value: String, label: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = color)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
