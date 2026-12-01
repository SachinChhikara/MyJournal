package com.myjournal.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        // Milestone 0 pages had no image payload. Keep entries; replace the unused drawing placeholder.
        db.execSQL("DROP TABLE ocr_pages")
        db.execSQL("DROP TABLE pages")
        db.execSQL("CREATE TABLE IF NOT EXISTS `page_images` (`id` TEXT NOT NULL, `entryId` TEXT NOT NULL, `position` INTEGER NOT NULL, `imageRef` TEXT NOT NULL, `originalRef` TEXT NOT NULL, `thumbnailRef` TEXT NOT NULL, `width` INTEGER NOT NULL, `height` INTEGER NOT NULL, `source` TEXT NOT NULL, `imageRevision` INTEGER NOT NULL, PRIMARY KEY(`id`), FOREIGN KEY(`entryId`) REFERENCES `entries`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_page_images_entryId` ON `page_images` (`entryId`)")
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_page_images_entryId_position` ON `page_images` (`entryId`, `position`)")
        db.execSQL("CREATE TABLE IF NOT EXISTS `ocr_pages` (`pageId` TEXT NOT NULL, `text` TEXT NOT NULL, `modelVersion` TEXT NOT NULL, `sourceRevision` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`pageId`), FOREIGN KEY(`pageId`) REFERENCES `page_images`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_ocr_pages_updatedAt` ON `ocr_pages` (`updatedAt`)")
    }
}

val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `entries` ADD COLUMN `body` TEXT NOT NULL DEFAULT ''")
    }
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `entries` ADD COLUMN `coverArt` TEXT")
        db.execSQL("ALTER TABLE `entries` ADD COLUMN `coverImageRef` TEXT")
    }
}

val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS `gratitude_notes` (`id` TEXT NOT NULL, `noteDate` TEXT NOT NULL, `text` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, PRIMARY KEY(`id`))")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_gratitude_notes_noteDate` ON `gratitude_notes` (`noteDate`)")
    }
}

val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.query("SELECT id, name FROM notebooks ORDER BY sortOrder, name, id").use { notebooks ->
            while (notebooks.moveToNext()) {
                val notebookId = notebooks.getString(0)
                val name = notebooks.getString(1).trim()
                if (name.isEmpty()) continue
                val normalized = name.lowercase()
                db.execSQL(
                    "INSERT OR IGNORE INTO tags (id, nameNormalized, displayName) VALUES (?, ?, ?)",
                    arrayOf(java.util.UUID.randomUUID().toString(), normalized, name)
                )
                db.execSQL(
                    """
                    INSERT OR IGNORE INTO entry_tags (entryId, tagId)
                    SELECT e.id, t.id FROM entries e CROSS JOIN tags t
                    WHERE e.notebookId = ? AND t.nameNormalized = ?
                    """.trimIndent(),
                    arrayOf(notebookId, normalized)
                )
            }
        }
    }
}

val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE tags ADD COLUMN colour TEXT")
        db.execSQL("ALTER TABLE tags ADD COLUMN description TEXT")
        db.execSQL("ALTER TABLE tags ADD COLUMN pinned INTEGER NOT NULL DEFAULT 0")
    }
}
