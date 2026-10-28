package com.myjournal.data

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import android.content.Context
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MigrationHarnessTest {
    @Test fun schemaOneOpensOnDiskAndReopens() {
        runBlocking {
            val context = ApplicationProvider.getApplicationContext<Context>()
            val name = "migration-harness.db"
            context.deleteDatabase(name)
            val first = Room.databaseBuilder(context, JournalDatabase::class.java, name).build()
            val id = try {
                assertEquals(1, first.openHelper.readableDatabase.version)
                EntryRepository(first).create(LocalDate.parse("2026-01-01"), "Fictional persisted entry").id
            } finally { first.close() }
            val second = Room.databaseBuilder(context, JournalDatabase::class.java, name).build()
            try {
                assertEquals(1, second.openHelper.readableDatabase.version)
                assertEquals("Fictional persisted entry", EntryRepository(second).load(id)?.title)
            } finally { second.close() }
            context.deleteDatabase(name)
        }
    }
}
