package com.example.kana_pairs.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.kana_pairs.KanaApp
import com.example.kana_pairs.data.ThemeMode
import com.example.kana_pairs.notify.Reminders
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as KanaApp
    val repo = app.container.settings
    val settings by repo.flow.collectAsState(initial = null)
    val scope = rememberCoroutineScope()

    val s = settings
    if (s == null) {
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
        ScreenHeader("Settings", onBack)

        SectionCard {
            Text("Appearance", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("System" to ThemeMode.SYSTEM, "Light" to ThemeMode.LIGHT, "Dark" to ThemeMode.DARK)
                    .forEach { (label, mode) ->
                        FilterChip(
                            selected = s.themeMode == mode,
                            onClick = { scope.launch { repo.setThemeMode(mode) } },
                            label = { Text(label) },
                        )
                    }
            }
        }

        SectionCard {
            Text("Learning", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            LabeledSlider(
                label = "New cards per day",
                value = s.newPerDay,
                range = 5f..50f,
                steps = 8,
                display = { "$it" },
            ) { scope.launch { repo.setNewPerDay(it) } }
            LabeledSlider(
                label = "Daily XP goal",
                value = s.dailyGoalXp,
                range = 10f..200f,
                steps = 18,
                display = { "$it XP" },
            ) { scope.launch { repo.setDailyGoalXp(it) } }
        }

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Daily reminder", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "A nudge when your cards are due",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = s.reminderEnabled,
                    onCheckedChange = { enabled ->
                        scope.launch {
                            repo.setReminderEnabled(enabled)
                            if (enabled) Reminders.schedule(context, s.reminderHour)
                            else Reminders.cancel(context)
                        }
                    },
                )
            }
            if (s.reminderEnabled) {
                Spacer(Modifier.height(4.dp))
                LabeledSlider(
                    label = "Remind me at",
                    value = s.reminderHour,
                    range = 0f..23f,
                    steps = 22,
                    display = { "%02d:00".format(it) },
                ) {
                    scope.launch {
                        repo.setReminderHour(it)
                        Reminders.schedule(context, it)
                    }
                }
            }
        }

        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Audio", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Speak the Japanese when the answer is shown",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = s.audioEnabled,
                    onCheckedChange = { scope.launch { repo.setAudioEnabled(it) } },
                )
            }
        }

        Text(
            "Anki's SM-2 scheduling under the hood — no decks, just study.\nがんばって!",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
        )
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    display: (Int) -> String,
    onCommit: (Int) -> Unit,
) {
    var current by remember(value) { mutableFloatStateOf(value.toFloat()) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text(display(current.roundToInt()), fontWeight = FontWeight.Bold, fontSize = 14.sp)
    }
    Slider(
        value = current,
        onValueChange = { current = it },
        valueRange = range,
        steps = steps,
        onValueChangeFinished = { onCommit(current.roundToInt()) },
    )
}
