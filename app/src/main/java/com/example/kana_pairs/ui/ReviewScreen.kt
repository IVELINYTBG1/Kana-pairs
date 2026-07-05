package com.example.kana_pairs.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.kana_pairs.AppContainer
import com.example.kana_pairs.KanaApp
import com.example.kana_pairs.data.Card
import com.example.kana_pairs.data.ReviewLog
import com.example.kana_pairs.data.applySched
import com.example.kana_pairs.domain.CardType
import com.example.kana_pairs.domain.Script
import com.example.kana_pairs.data.sched
import com.example.kana_pairs.ui.ReviewViewModel.Phase
import com.example.kana_pairs.domain.CardState
import com.example.kana_pairs.domain.Rating
import com.example.kana_pairs.domain.Scheduler
import com.example.kana_pairs.domain.currentStreak
import com.example.kana_pairs.domain.dayIndexOf
import com.example.kana_pairs.domain.xpFor
import com.example.kana_pairs.ui.theme.Duo
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ReviewViewModel(private val c: AppContainer) : ViewModel() {

    sealed interface Phase {
        data object Loading : Phase
        data class Question(val card: Card, val revealed: Boolean) : Phase
        data class Done(val answered: Int, val xp: Int, val streak: Int) : Phase
        data object Empty : Phase
    }

    var phase by mutableStateOf<Phase>(Phase.Loading)
        private set
    var sessionXp by mutableStateOf(0)
        private set
    var progress by mutableStateOf(0f)
        private set
    var newLeft by mutableStateOf(0)
        private set
    var learnLeft by mutableStateOf(0)
        private set
    var reviewLeft by mutableStateOf(0)
        private set
    var canUndo by mutableStateOf(false)
        private set

    private var newAllowance = 0
    private var answeredCount = 0
    private var audio = true
    private var undoSnapshot: Card? = null
    private var undoLogId = 0L
    private var undoXp = 0

    init {
        viewModelScope.launch {
            val s = c.settings.flow.first()
            audio = s.audioEnabled
            newAllowance = (s.newPerDay - c.dao.introducedOn(dayIndexOf(now()))).coerceAtLeast(0)
            advance()
        }
    }

    private fun now() = System.currentTimeMillis()

    private suspend fun advance() {
        val now = now()
        learnLeft = c.dao.learningCount(now)
        reviewLeft = c.dao.reviewCount(now)
        newLeft = minOf(c.dao.newCount(), newAllowance)
        val remaining = learnLeft + reviewLeft + newLeft
        if (answeredCount + remaining > 0) {
            progress = maxOf(progress, answeredCount.toFloat() / (answeredCount + remaining))
        }
        val next = pickNext(now)
        phase = when {
            next != null -> Phase.Question(next, revealed = false)
            answeredCount == 0 -> Phase.Empty
            else -> Phase.Done(answeredCount, sessionXp, currentStreak(c.dao.reviewDays(), dayIndexOf(now)))
        }
        if (next == null) progress = 1f
    }

    /**
     * Anki-style queue: learning cards that are due always win; new cards are
     * interleaved between reviews; when nothing else remains, learning cards
     * within the 20-minute learn-ahead window are shown early.
     */
    private suspend fun pickNext(now: Long): Card? {
        c.dao.nextLearning(now)?.let { return it }
        val newCard = if (newAllowance > 0) c.dao.nextNew() else null
        val review = c.dao.nextReview(now)
        return when {
            newCard != null && (review == null || answeredCount % 4 == 0) -> newCard
            review != null -> review
            newCard != null -> newCard
            else -> c.dao.nextLearning(now + Scheduler.LEARN_AHEAD_MS)
        }
    }

    fun previews(card: Card): Map<Rating, String> {
        val now = now()
        return Rating.entries.associateWith { Scheduler.previewLabel(card.sched(), it, now) }
    }

    fun reveal() {
        val q = phase as? Phase.Question ?: return
        if (q.revealed) return
        phase = q.copy(revealed = true)
        if (audio) c.speaker.speak(q.card.front)
    }

    fun speak() {
        (phase as? Phase.Question)?.let { c.speaker.speak(it.card.front) }
    }

    fun answer(rating: Rating) {
        val q = phase as? Phase.Question ?: return
        if (!q.revealed) return
        viewModelScope.launch {
            val card = q.card
            val now = now()
            val today = dayIndexOf(now)
            val next = Scheduler.answer(card.sched(), rating, now)
            var updated = card.applySched(next).copy(modifiedAt = now)
            if (card.state == CardState.NEW) {
                updated = updated.copy(firstReviewDay = today)
                newAllowance = (newAllowance - 1).coerceAtLeast(0)
            }
            if (next.leech && !card.suspended) {
                updated = updated.copy(suspended = true)
            }
            val xp = xpFor(rating)
            undoLogId = c.dao.insertLog(
                ReviewLog(
                    cardId = card.id, ts = now, dayIdx = today, rating = rating.value,
                    xp = xp, stateAfter = next.state, ivlAfter = next.ivlDays,
                ),
            )
            c.dao.updateCard(updated)
            undoSnapshot = card
            undoXp = xp
            canUndo = true
            sessionXp += xp
            answeredCount++
            advance()
        }
    }

    fun undo() {
        val snapshot = undoSnapshot ?: return
        viewModelScope.launch {
            c.dao.updateCard(snapshot)
            c.dao.deleteLog(undoLogId)
            if (snapshot.state == CardState.NEW) newAllowance++
            sessionXp -= undoXp
            answeredCount = (answeredCount - 1).coerceAtLeast(0)
            undoSnapshot = null
            canUndo = false
            val now = now()
            learnLeft = c.dao.learningCount(now)
            reviewLeft = c.dao.reviewCount(now)
            newLeft = minOf(c.dao.newCount(), newAllowance)
            phase = Phase.Question(snapshot, revealed = false)
        }
    }
}

@Composable
fun ReviewScreen(onExit: () -> Unit) {
    val app = LocalContext.current.applicationContext as KanaApp
    val vm: ReviewViewModel = viewModel { ReviewViewModel(app.container) }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .padding(16.dp),
    ) {
        when (val phase = vm.phase) {
            Phase.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }

            is Phase.Question -> QuestionView(vm, phase, onExit)

            is Phase.Done -> CompleteView(
                emoji = "🎉",
                title = "Session complete!",
                subtitle = "よくできました — well done.",
                xp = phase.xp,
                answered = phase.answered,
                streak = phase.streak,
                onContinue = onExit,
            )

            Phase.Empty -> CompleteView(
                emoji = "🌸",
                title = "All caught up!",
                subtitle = "Nothing is due right now. Come back later.",
                xp = null,
                answered = null,
                streak = null,
                onContinue = onExit,
            )
        }
    }
}

@Composable
private fun QuestionView(vm: ReviewViewModel, phase: Phase.Question, onExit: () -> Unit) {
    val card = phase.card

    Column(Modifier.fillMaxSize()) {
        // Top bar: close · progress · undo · session XP
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onExit) {
                Icon(Icons.Rounded.Close, "End session", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val animated by animateFloatAsState(vm.progress, label = "sessionProgress")
            FatProgressBar(animated, Modifier.weight(1f))
            IconButton(onClick = { vm.undo() }, enabled = vm.canUndo) {
                Icon(
                    Icons.AutoMirrored.Rounded.Undo, "Undo",
                    tint = if (vm.canUndo) MaterialTheme.colorScheme.onSurfaceVariant
                    else MaterialTheme.colorScheme.outlineVariant,
                )
            }
            Icon(Icons.Rounded.Bolt, null, tint = Duo.Yellow, modifier = Modifier.size(18.dp))
            Text("${vm.sessionXp}", fontWeight = FontWeight.ExtraBold)
        }

        // Remaining counts, Anki color-coding
        Row(
            Modifier.fillMaxWidth().padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
        ) {
            RemainingCount(vm.newLeft, Duo.Blue)
            Text("  ·  ", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            RemainingCount(vm.learnLeft, Duo.Red)
            Text("  ·  ", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
            RemainingCount(vm.reviewLeft, Duo.Green)
        }

        // The card
        val shape = RoundedCornerShape(24.dp)
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(shape)
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .clickable { vm.reveal() }
                .padding(20.dp)
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val badge = when (card.state) {
                CardState.NEW -> "NEW" to Duo.Blue
                CardState.LEARNING, CardState.RELEARNING -> "LEARNING" to Duo.Red
                else -> null
            }
            if (badge != null) {
                Text(
                    badge.first,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.5.sp,
                    color = badge.second,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(badge.second.copy(alpha = 0.15f))
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }

            Spacer(Modifier.weight(1f))

            val frontSize = when {
                card.type == CardType.KANA && card.front.length == 1 -> 100.sp
                card.type == CardType.KANA -> 76.sp
                card.front.length <= 5 -> 44.sp
                else -> 34.sp
            }
            Text(
                card.front,
                fontSize = frontSize,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                lineHeight = frontSize * 1.15,
            )

            if (phase.revealed) {
                HorizontalDivider(
                    Modifier.padding(vertical = 18.dp),
                    color = MaterialTheme.colorScheme.outlineVariant,
                )
                Text(
                    card.romaji,
                    fontSize = 34.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(10.dp))
                if (card.type == CardType.KANA) {
                    Text(card.pair, fontSize = 40.sp, fontWeight = FontWeight.Bold)
                    Text(
                        if (card.script == Script.HIRAGANA) "katakana pair" else "hiragana pair",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Text(
                        card.meaning,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                    )
                }
                Spacer(Modifier.height(4.dp))
                IconButton(onClick = { vm.speak() }) {
                    Icon(
                        Icons.AutoMirrored.Rounded.VolumeUp, "Play audio",
                        tint = MaterialTheme.colorScheme.secondary,
                    )
                }
            } else {
                Spacer(Modifier.height(18.dp))
                Text(
                    "tap to reveal",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.weight(1f))
        }

        Spacer(Modifier.height(14.dp))

        // Anki's four answers in Duolingo clothes, with interval previews
        if (!phase.revealed) {
            ChunkyButton(
                "SHOW ANSWER",
                Modifier.fillMaxWidth(),
                color = Duo.Blue,
                edgeColor = Duo.BlueEdge,
                onClick = { vm.reveal() },
            )
        } else {
            val previews = remember(card.id, card.state, card.step) { vm.previews(card) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ChunkyButton(
                    "AGAIN", Modifier.weight(1f), Duo.Red, Duo.RedEdge,
                    subLabel = previews[Rating.AGAIN],
                ) { vm.answer(Rating.AGAIN) }
                ChunkyButton(
                    "HARD", Modifier.weight(1f), Duo.Orange, Duo.OrangeEdge,
                    subLabel = previews[Rating.HARD],
                ) { vm.answer(Rating.HARD) }
                ChunkyButton(
                    "GOOD", Modifier.weight(1f), Duo.Green, Duo.GreenEdge,
                    subLabel = previews[Rating.GOOD],
                ) { vm.answer(Rating.GOOD) }
                ChunkyButton(
                    "EASY", Modifier.weight(1f), Duo.Blue, Duo.BlueEdge,
                    subLabel = previews[Rating.EASY],
                ) { vm.answer(Rating.EASY) }
            }
        }
    }
}

@Composable
private fun RemainingCount(n: Int, color: Color) {
    Text("$n", color = color, fontSize = 13.sp, fontWeight = FontWeight.Bold)
}

@Composable
private fun CompleteView(
    emoji: String,
    title: String,
    subtitle: String,
    xp: Int?,
    answered: Int?,
    streak: Int?,
    onContinue: () -> Unit,
) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.weight(1f))
        Text(emoji, fontSize = 72.sp)
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontSize = 26.sp)
        Spacer(Modifier.height(8.dp))
        Text(
            subtitle,
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (xp != null && answered != null && streak != null) {
            Spacer(Modifier.height(24.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatPill("+$xp XP", Duo.Yellow) { Icon(Icons.Rounded.Bolt, null, tint = Duo.Yellow, modifier = Modifier.size(18.dp)) }
                StatPill("$answered cards", Duo.Blue) { Text("🃏", fontSize = 15.sp) }
                StatPill("$streak day${if (streak == 1) "" else "s"}", Duo.Orange) {
                    Icon(Icons.Rounded.LocalFireDepartment, null, tint = Duo.Orange, modifier = Modifier.size(18.dp))
                }
            }
        }
        Spacer(Modifier.weight(1f))
        ChunkyButton("CONTINUE", Modifier.fillMaxWidth(), onClick = onContinue)
    }
}

@Composable
private fun StatPill(text: String, color: Color, icon: @Composable () -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(12.dp))
            .background(color.copy(alpha = 0.14f))
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        icon()
        Spacer(Modifier.size(6.dp))
        Text(text, fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
}
