package com.example.kana_pairs.wear

import android.app.Application
import androidx.room.Room
import com.example.kana_pairs.data.KanaDb
import com.example.kana_pairs.data.Seed
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class WearApp : Application() {

    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val db by lazy {
        Room.databaseBuilder(this, KanaDb::class.java, "kana.db")
            .addMigrations(KanaDb.MIGRATION_1_2)
            .build()
    }

    val dao get() = db.dao()

    override fun onCreate() {
        super.onCreate()
        scope.launch {
            if (dao.cardCount() == 0) dao.insertCards(Seed.cards())
        }
    }
}
