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
    @Test fun migratesNotebookMembershipsToExistingTags() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-5-6.db"
        context.deleteDatabase(name)
        try {
            openSchema(context, name, 5).use { db ->
                db.execSQL("INSERT INTO notebooks VALUES ('n1', '  CAFÉ  ', NULL, 0), ('n2', 'Travel', NULL, 1)")
                db.execSQL("INSERT INTO tags VALUES ('existing', 'café', 'Café')")
                db.execSQL("""
                    INSERT INTO entries (id, journalDate, createdAt, updatedAt, notebookId, kind, deletedAt, revision, body)
                    VALUES ('saved', '2026-01-01', 1, 1, 'n1', 'JOURNAL', NULL, 0, 'Saved'),
                           ('deleted', '2026-01-02', 1, 1, 'n2', 'JOURNAL', 2, 1, 'Deleted')
                """.trimIndent())
                db.execSQL("INSERT INTO entry_tags VALUES ('saved', 'existing')")
            }
            val migrated = Room.databaseBuilder(context, JournalDatabase::class.java, name)
                .addMigrations(MIGRATION_5_6, MIGRATION_6_7).build()
            migrated.useJournal { db ->
                val organization = db.organization()
                val existing = organization.tagsForEntry("saved").single()
                assertEquals(TagEntity("existing", "café", "Café"), existing)
                assertEquals("Travel", organization.tagsForEntry("deleted").single().displayName)
                assertEquals("Saved", db.entries().get("saved")?.body)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
    @Test fun migratesVersionThreeAndPreservesEntries() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-3-4.db"
        context.deleteDatabase(name)
        openSchema(context, name, 3).use { db ->
            db.execSQL("INSERT INTO entries (id,journalDate,title,createdAt,updatedAt,notebookId,kind,deletedAt,revision,body) VALUES ('before-cover','2026-11-04','Saved writing',1,1,NULL,'JOURNAL',NULL,0,'A note')")
        }
        val migrated = Room.databaseBuilder(context, JournalDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).build()
        try {
            assertEquals(7, migrated.openHelper.readableDatabase.version)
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
            val first = Room.databaseBuilder(context, JournalDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).build()
            val id = try {
                assertEquals(7, first.openHelper.readableDatabase.version)
                EntryRepository(first).create(LocalDate.parse("2026-01-01"), "Fictional persisted entry").id
            } finally { first.close() }
            val second = Room.databaseBuilder(context, JournalDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).build()
            try {
                assertEquals(7, second.openHelper.readableDatabase.version)
                assertEquals("Fictional persisted entry", EntryRepository(second).load(id)?.title)
            } finally { second.close() }
            context.deleteDatabase(name)
        }
    }
    @Test fun migratesVersionOneAndKeepsEntries() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val name = "migration-1-2.db"
        context.deleteDatabase(name)
        openSchema(context, name, 1).use { db ->
            db.execSQL("INSERT INTO entries (id,journalDate,title,createdAt,updatedAt,notebookId,kind,deletedAt,revision) VALUES ('fictional','2026-01-01','Fictional',1,1,NULL,'JOURNAL',NULL,0)")
        }
        val migrated = Room.databaseBuilder(context, JournalDatabase::class.java, name).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).build()
        try {
            assertEquals(7, migrated.openHelper.readableDatabase.version)
            runBlocking { assertEquals("Fictional", EntryRepository(migrated).load("fictional")?.title) }
        } finally { migrated.close() }
        context.deleteDatabase(name)
    }

    private fun openSchema(context: Context, name: String, version: Int): SQLiteDatabase {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val schema = assets.open("com.myjournal.data.JournalDatabase/$version.json").bufferedReader().use {
            JSONObject(it.readText()).getJSONObject("database")
        }
        val db = SQLiteDatabase.openOrCreateDatabase(context.getDatabasePath(name), null)
        try {
            val entities = schema.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                db.execSQL(entity.getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices") ?: continue
                for (j in 0 until indices.length()) {
                    db.execSQL(indices.getJSONObject(j).getString("createSql").replace("${'$'}{TABLE_NAME}", table))
                }
            }
            db.version = version
            return db
        } catch (error: Exception) {
            db.close()
            throw error
        }
    }
}
