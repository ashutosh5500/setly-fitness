package com.setly.fitness.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

internal val measurementHistoryMigration = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE measurement_entries_new (
                id TEXT NOT NULL PRIMARY KEY, typeId TEXT NOT NULL, date TEXT NOT NULL, value REAL NOT NULL,
                time TEXT NOT NULL, comment TEXT NOT NULL,
                FOREIGN KEY (typeId) REFERENCES measurement_types(id) ON UPDATE NO ACTION ON DELETE RESTRICT
            )
        """.trimIndent())
        db.execSQL("""
            INSERT INTO measurement_entries_new (id, typeId, date, value, time, comment)
            SELECT 'local:' || typeId || ':' || date, typeId, date, value, '', '' FROM measurement_entries
        """.trimIndent())
        db.execSQL("DROP TABLE measurement_entries")
        db.execSQL("ALTER TABLE measurement_entries_new RENAME TO measurement_entries")
        db.execSQL("CREATE INDEX index_measurement_entries_typeId_date ON measurement_entries (typeId, date)")
    }
}
