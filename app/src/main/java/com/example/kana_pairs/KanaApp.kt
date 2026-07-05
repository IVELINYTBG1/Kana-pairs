package com.example.kana_pairs

import android.app.Application
import androidx.room.Room
import com.example.kana_pairs.data.KanaDb
import com.example.kana_pairs.data.Seed
import com.example.kana_pairs.data.SettingsRepo
import com.example.kana_pairs.notify.Reminders
import com.example.kana_pairs.speech.Speaker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class KanaApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        Reminders.createChannel(this)
        container.scope.launch {
            if (container.dao.cardCount() == 0) {
                container.dao.insertCards(Seed.cards())
            }
            val s = container.settings.flow.first()
            if (s.reminderEnabled) {
                Reminders.schedule(this@KanaApp, s.reminderHour)
            }
        }
    }
}

class AppContainer(val app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val db = Room.databaseBuilder(app, KanaDb::class.java, "kana.db")
        .addMigrations(KanaDb.MIGRATION_1_2)
        .build()
    val dao get() = db.dao()
    val settings = SettingsRepo(app)
    val speaker = Speaker(app)
}
