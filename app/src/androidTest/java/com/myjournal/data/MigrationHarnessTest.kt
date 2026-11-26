package com.myjournal.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import android.database.sqlite.SQLiteDatabase
import org.json.JSONObject
import android.content.Context
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationHarnessTest {
    @Test fun migratesVersionThreeAndPreservesEntries() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-3-4.db"
        context.deleteDatabase(name)
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val schema = JSONObject(assets.open("com.myjournal.data.JournalDatabase/3.json").bufferedReader().readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                entity.optJSONArray("indices")?.let { indices ->
                    for (j in 0 until indices.length()) db.execSQL(indices.getJSONObject(j).getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                }
            }
            db.execSQL("INSERT INTO entries (id,journalDate,title,createdAt,updatedAt,notebookId,kind,deletedAt,revision,body) VALUES ('before-cover','2026-11-04','Saved writing',1,1,NULL,'JOURNAL',NULL,0,'A note')")
            db.version = 3
        }
        val migrated = Room.databaseBuilder(context, JournalDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        try {
            assertEquals(5, migrated.openHelper.readableDatabase.version)
            runBlocking {
                val entry = EntryRepository(migrated).load("before-cover")!!
                assertEquals("A note", entry.body)
                assertEquals(null, entry.coverArt)
                assertEquals(null, entry.coverImageRef)
            }
        } finally { migrated.close() }
        context.deleteDatabase(name)
    }
    @Test fun schemaTwoOpensOnDiskAndReopens() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val name = "migration-harness.db"
            context.deleteDatabase(name)
            val first = Room.databaseBuilder(context, JournalDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
            val id = try {
                assertEquals(5, first.openHelper.readableDatabase.version)
                EntryRepository(first).create(LocalDate.parse("2026-01-01"), "Fictional persisted entry").id
            } finally { first.close() }
            val second = Room.databaseBuilder(context, JournalDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
            try {
                assertEquals(5, second.openHelper.readableDatabase.version)
                assertEquals("Fictional persisted entry", EntryRepository(second).load(id)?.title)
            } finally { second.close() }
            context.deleteDatabase(name)
        }
    }
    @Test fun migratesVersionOneAndKeepsEntries() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-1-2.db"
        context.deleteDatabase(name)
        val testAssets = InstrumentationRegistry.getInstrumentation().context.assets
        val schema = JSONObject(testAssets.open("com.myjournal.data.JournalDatabase/1.json").bufferedReader().readText()).getJSONObject("database")
        SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null).use { db ->
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices")
                if (indices != null) for (j in 0 until indices.length()) db.execSQL(indices.getJSONObject(j).getString("createSql").replace("${'$'}{TABLE_NAME}", table))
            }
            db.execSQL("INSERT INTO entries (id,journalDate,title,createdAt,updatedAt,notebookId,kind,deletedAt,revision) VALUES ('fictional','2026-01-01','Fictional',1,1,NULL,'JOURNAL',NULL,0)")
            db.version = 1
        }
        val migrated = Room.databaseBuilder(context, JournalDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5).build()
        try {
            assertEquals(5, migrated.openHelper.readableDatabase.version)
            runBlocking { assertEquals("Fictional", EntryRepository(migrated).load("fictional")?.title) }
        } finally { migrated.close() }
        context.deleteDatabase(name)
    }
}
