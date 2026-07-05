package com.example.kana_pairs.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [Card::class, ReviewLog::class, Tombstone::class],
    version = 2,
    exportSchema = true,
)
abstract class KanaDb : RoomDatabase() {
    abstract fun dao(): KanaDao

    companion object {
        /** v2: sync support — per-card modification time + deletion tombstones. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE cards ADD COLUMN modifiedAt INTEGER NOT NULL DEFAULT 0")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS tombstones (" +
                        "cardId INTEGER NOT NULL PRIMARY KEY, deletedAt INTEGER NOT NULL)",
                )
            }
        }
    }
}
