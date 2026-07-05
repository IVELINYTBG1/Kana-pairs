package com.example.kana_pairs.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.kana_pairs.AppContainer
import com.example.kana_pairs.KanaApp
import com.example.kana_pairs.data.Card
import com.example.kana_pairs.data.Seed
import com.example.kana_pairs.data.Tombstone
import com.example.kana_pairs.data.isCustom
import com.example.kana_pairs.domain.CardState
import com.example.kana_pairs.domain.CardType
import com.example.kana_pairs.domain.Category
import com.example.kana_pairs.domain.Romaji
import com.example.kana_pairs.domain.Scheduler
import com.example.kana_pairs.domain.Script
import com.example.kana_pairs.domain.formatDays
import com.example.kana_pairs.domain.newCustomCardId
import com.example.kana_pairs.domain.relativeTime
import com.example.kana_pairs.ui.theme.Duo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class BrowseViewModel(private val c: AppContainer) : ViewModel() {

    private val seed = Seed.cards()

    val query = MutableStateFlow("")
    val filter = MutableStateFlow(0) // 0 all · 1 hiragana · 2 katakana · 3 words · 4 mine

    val cards: StateFlow<List<Card>> =
        combine(c.dao.allCardsFlow(), query, filter) { all, q, f ->
            all.filter { card ->
                val matchesFilter = when (f) {
                    1 -> card.type == CardType.KANA && card.script == Script.HIRAGANA
                    2 -> card.type == CardType.KANA && card.script == Script.KATAKANA
                    3 -> card.type == CardType.WORD
                    4 -> card.isCustom
                    else -> true
                }
                val matchesQuery = q.isBlank() ||
                    card.front.contains(q) ||
                    card.pair.contains(q) ||
                    card.romaji.contains(q, ignoreCase = true) ||
                    card.meaning.contains(q, ignoreCase = true)
                matchesFilter && matchesQuery
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Built-in cards that were deleted from the collection. */
    val missing: StateFlow<List<Card>> =
        c.dao.allCardsFlow().map { all ->
            val ids = all.mapTo(HashSet()) { it.id }
            seed.filter { it.id !in ids }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun restoreMissing() {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            // A fresh modifiedAt out-dates any old tombstone, so sync won't re-delete them.
            c.dao.insertCards(missing.value.map { it.copy(modifiedAt = now) })
        }
    }

    fun addWord(front: String, romaji: String, meaning: String) {
        viewModelScope.launch {
            val now = System.currentTimeMillis()
            val taken = c.dao.allCardsOnce().mapTo(HashSet()) { it.id }
            // Random ids can't collide across devices, which keeps sync merges clean.
            val id = newCustomCardId { it in taken }
            c.dao.insertCards(
                listOf(
                    Card(
                        id = id, type = CardType.WORD, script = Script.MIXED,
                        front = front, pair = "", romaji = romaji, meaning = meaning,
                        category = Category.CUSTOM,
                        // Negative ord puts your own words at the front of the new-card queue.
                        ord = -id,
                        modifiedAt = now,
                    ),
                ),
            )
        }
    }

    fun deleteCard(card: Card) {
        viewModelScope.launch {
            c.dao.deleteCard(card)
            c.dao.upsertTombstones(listOf(Tombstone(card.id, System.currentTimeMillis())))
        }
    }

    fun setSuspended(card: Card, suspended: Boolean) {
        viewModelScope.launch {
            c.dao.updateCard(card.copy(suspended = suspended, modifiedAt = System.currentTimeMillis()))
        }
    }

    fun resetCard(card: Card) {
        viewModelScope.launch {
            c.dao.updateCard(
                card.copy(
                    state = CardState.NEW, step = 0, ease = Scheduler.START_EASE,
                    ivl = 0.0, due = 0, lapses = 0, reps = 0,
                    suspended = false, firstReviewDay = -1,
                    modifiedAt = System.currentTimeMillis(),
                ),
            )
        }
    }
}

@Composable
fun BrowseScreen(onBack: () -> Unit) {
    val app = LocalContext.current.applicationContext as KanaApp
    val vm: BrowseViewModel = viewModel { BrowseViewModel(app.container) }
    val cards by vm.cards.collectAsState()
    val missing by vm.missing.collectAsState()
    val query by vm.query.collectAsState()
    val filter by vm.filter.collectAsState()
    var detail by remember { mutableStateOf<Card?>(null) }
    var showAdd by remember { mutableStateOf(false) }
    var showMissing by remember { mutableStateOf(false) }

    Column(
        Modifier
            .fillMaxSize()
            .systemBarsPadding()
            .imePadding()
            .padding(horizontal = 16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
            }
            Spacer(Modifier.size(4.dp))
            Text("Cards", style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            IconButton(onClick = { showAdd = true }) {
                Icon(Icons.Rounded.Add, "Add a word", tint = MaterialTheme.colorScheme.primary)
            }
        }

        OutlinedTextField(
            value = query,
            onValueChange = { vm.query.value = it },
            modifier = Modifier.fillMaxWidth(),
            placeholder = { Text("Search kana, romaji, meaning…") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
        )

        Row(
            Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf("All", "ひらがな", "カタカナ", "Words", "Mine").forEachIndexed { i, label ->
                FilterChip(
                    selected = filter == i,
                    onClick = { vm.filter.value = i },
                    label = { Text(label) },
                )
            }
        }

        if (missing.isNotEmpty()) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Duo.Orange.copy(alpha = 0.14f))
                    .clickable { showMissing = true }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Rounded.Warning, null, tint = Duo.Orange, modifier = Modifier.size(18.dp))
                Spacer(Modifier.size(8.dp))
                Text(
                    "${missing.size} built-in card${if (missing.size == 1) "" else "s"} missing — tap to view",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    "RESTORE",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 1.sp,
                    color = Duo.Orange,
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { vm.restoreMissing() }
                        .padding(horizontal = 6.dp, vertical = 4.dp),
                )
            }
        }

        LazyColumn(Modifier.fillMaxSize()) {
            items(cards, key = { it.id }) { card ->
                CardRow(card, onClick = { detail = card })
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }

    detail?.let { card ->
        // Pull the freshest copy in case it changed underneath the dialog.
        val current = cards.find { it.id == card.id } ?: card
        CardDetailDialog(
            card = current,
            onDismiss = { detail = null },
            onSuspendToggle = { vm.setSuspended(current, !current.suspended) },
            onReset = { vm.resetCard(current) },
            onDelete = { vm.deleteCard(current) },
        )
    }

    if (showAdd) {
        AddWordDialog(
            onDismiss = { showAdd = false },
            onAdd = { front, romaji, meaning -> vm.addWord(front, romaji, meaning) },
        )
    }

    if (showMissing) {
        MissingCardsDialog(
            missing = missing,
            onRestore = { vm.restoreMissing() },
            onDismiss = { showMissing = false },
        )
    }
}

private fun stateLabel(card: Card): Pair<String, Color> = when {
    card.suspended -> "suspended" to Color(0xFF8B949E)
    card.state == CardState.NEW -> "new" to Duo.Blue
    card.state == CardState.LEARNING -> "learning" to Duo.Red
    card.state == CardState.RELEARNING -> "relearning" to Duo.Orange
    else -> "review" to Duo.Green
}

@Composable
private fun CardRow(card: Card, onClick: () -> Unit) {
    val (label, color) = stateLabel(card)
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            card.front,
            fontSize = 24.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.width(88.dp),
            maxLines = 1,
        )
        Column(Modifier.weight(1f)) {
            val secondary = if (card.type == CardType.KANA) {
                "${card.romaji} · ${card.pair}"
            } else {
                "${card.romaji} · ${card.meaning}"
            }
            Text(secondary, fontSize = 14.sp, maxLines = 1)
            Row {
                Text(label, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = color)
                if (card.isCustom) {
                    Text(
                        " · mine",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (card.state == CardState.REVIEW) {
                    Text(
                        " · every ${formatDays(card.ivl)}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun AddWordDialog(
    onDismiss: () -> Unit,
    onAdd: (front: String, romaji: String, meaning: String) -> Unit,
) {
    var input by remember { mutableStateOf("") }
    var meaning by remember { mutableStateOf("") }
    var katakana by remember { mutableStateOf(false) }

    val isJapanese = Romaji.containsKana(input)
    val front = if (isJapanese) input.trim() else Romaji.toKana(input, katakana)
    val romaji = if (isJapanese) Romaji.toRomaji(input) else input.trim().lowercase()
    val valid = front.isNotBlank() && romaji.isNotBlank() && meaning.isNotBlank()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add a word", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text("Word — romaji or kana") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
                Text(
                    "aa · ii · - for long vowels, nn for ん",
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                Spacer(Modifier.height(10.dp))
                if (input.isNotBlank()) {
                    if (isJapanese) {
                        Text(front, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text(
                            "reading: $romaji",
                            fontSize = 13.sp,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Bold,
                        )
                    } else {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = !katakana,
                                onClick = { katakana = false },
                                label = { Text(Romaji.toKana(input, katakana = false), fontSize = 16.sp) },
                            )
                            FilterChip(
                                selected = katakana,
                                onClick = { katakana = true },
                                label = { Text(Romaji.toKana(input, katakana = true), fontSize = 16.sp) },
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                OutlinedTextField(
                    value = meaning,
                    onValueChange = { meaning = it },
                    label = { Text("Meaning (English)") },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = valid,
                onClick = {
                    onAdd(front, romaji, meaning.trim())
                    onDismiss()
                },
            ) { Text("Add", fontWeight = FontWeight.Bold) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@Composable
private fun MissingCardsDialog(
    missing: List<Card>,
    onRestore: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Missing built-in cards", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(
                    "These ship with the app but aren't in your collection:",
                    fontSize = 13.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Column(
                    Modifier
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    missing.forEach { card ->
                        Row(
                            Modifier.padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                card.front,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.width(88.dp),
                                maxLines = 1,
                            )
                            Text(
                                card.romaji + " · " + card.meaning.ifEmpty { card.pair },
                                fontSize = 13.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onRestore(); onDismiss() }) {
                Text("Restore all", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}

@Composable
private fun CardDetailDialog(
    card: Card,
    onDismiss: () -> Unit,
    onSuspendToggle: () -> Unit,
    onReset: () -> Unit,
    onDelete: () -> Unit,
) {
    val (label, color) = stateLabel(card)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (card.type == CardType.KANA) "${card.front} · ${card.pair}" else card.front,
                fontWeight = FontWeight.Bold,
            )
        },
        text = {
            Column {
                Text("Reading: ${card.romaji}")
                if (card.meaning.isNotEmpty()) Text("Meaning: ${card.meaning}")
                Spacer(Modifier.height(8.dp))
                Row {
                    Text("State: ")
                    Text(label, color = color, fontWeight = FontWeight.Bold)
                }
                if (card.state == CardState.REVIEW) {
                    Text("Interval: ${formatDays(card.ivl)} · due ${relativeTime(System.currentTimeMillis(), card.due)}")
                }
                Text("Ease: ${(card.ease * 100).toInt()}% · reps: ${card.reps} · lapses: ${card.lapses}")
                Spacer(Modifier.height(8.dp))
                Row {
                    TextButton(onClick = { onReset(); onDismiss() }) {
                        Text("Reset progress")
                    }
                    TextButton(onClick = { onDelete(); onDismiss() }) {
                        Text(
                            if (card.isCustom) "Delete" else "Delete (restorable)",
                            color = Duo.Red,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSuspendToggle(); onDismiss() }) {
                Text(if (card.suspended) "Unsuspend" else "Suspend")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        },
    )
}
