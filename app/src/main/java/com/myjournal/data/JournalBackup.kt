package com.myjournal.data

import android.content.Context
import android.net.Uri
import androidx.sqlite.db.SupportSQLiteDatabase
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import net.zetetic.database.sqlcipher.SQLiteDatabase

internal object JournalBackup {
    private const val BACKUP_TABLE = "myjournal_backup_file_chunks_v1"
    private const val RESTORE_DB = "journal-restore.db"
    private const val CHUNK_SIZE = 256 * 1024
    private const val MAX_FILE_BYTES = 64 * 1024 * 1024
    private val photo = Regex("[0-9a-f-]{36}-(image|original|thumb)\\.jpg")
    private val draft = Regex("(new|entry-[0-9a-f-]{36})\\.enc")
    private val roots = listOf("journal-images/durable", "journal-images/staging", "writing-drafts")
    private const val PHOTO_REFS = "SELECT imageRef FROM page_images UNION SELECT originalRef FROM page_images UNION SELECT thumbnailRef FROM page_images UNION SELECT coverImageRef FROM entries WHERE coverImageRef IS NOT NULL"
    private val tables = listOf(
        "notebooks", "entries", "page_images", "tags", "entry_tags", "ocr_pages",
        "reflections", "attachments", "gratitude_notes"
    )

    fun isEmpty(context: Context, database: SupportSQLiteDatabase): Boolean =
        tables.all { name ->
            database.query("SELECT 1 FROM $name LIMIT 1").use { !it.moveToFirst() }
        } && files(context.filesDir).none()

    @Synchronized
    fun save(context: Context, uri: Uri, phrase: String) {
        require(phrase.length >= 16)
        withTemporaryArchive(context) { archive ->
            SQLiteDatabase.openOrCreateDatabase(archive, phrase, null, null).use { backup ->
                val source = context.getDatabasePath(EncryptedJournalDatabase.ENCRYPTED)
                copyDatabaseInto(backup, source, EncryptedJournalDatabase.password(context))
                backup.execSQL(
                    "CREATE TABLE $BACKUP_TABLE (path TEXT NOT NULL, part INTEGER NOT NULL, payload BLOB NOT NULL, PRIMARY KEY (path, part))"
                )
                backup.beginTransaction()
                try {
                    for (file in files(context.filesDir)) {
                        val path = file.relativeTo(context.filesDir).invariantSeparatorsPath
                        val clear = JournalFileCipher.decrypt(label(path), file.readBytes())
                        try {
                            require(clear.isNotEmpty() && clear.size <= MAX_FILE_BYTES)
                            for (offset in clear.indices step CHUNK_SIZE) {
                                val chunk = clear.copyOfRange(offset, minOf(offset + CHUNK_SIZE, clear.size))
                                try {
                                    backup.execSQL("INSERT INTO $BACKUP_TABLE VALUES (?, ?, ?)",
                                        arrayOf(path, offset / CHUNK_SIZE, chunk))
                                } finally {
                                    chunk.fill(0)
                                }
                            }
                        } finally {
                            clear.fill(0)
                        }
                    }
                    backup.rawQuery(PHOTO_REFS, emptyArray<String>()).use { refs ->
                        while (refs.moveToNext()) {
                            backup.rawQuery("SELECT 1 FROM $BACKUP_TABLE WHERE path = ? AND part = 0",
                                arrayOf("journal-images/durable/${refs.getString(0)}")).use {
                                check(it.moveToFirst()) { "A saved photo is missing from the backup" }
                            }
                        }
                    }
                    backup.setTransactionSuccessful()
                } finally {
                    backup.endTransaction()
                }
                verify(backup)
            }
            val output = checkNotNull(context.contentResolver.openOutputStream(uri, "wt"))
            output.use { stream -> archive.inputStream().use { it.copyTo(stream) } }
        }
    }

    @Synchronized
    fun prepareRestore(context: Context, uri: Uri, phrase: String, database: SupportSQLiteDatabase) {
        check(isEmpty(context, database)) { "Restore requires an empty journal" }
        val pending = pendingDirectory(context)
        check(!File(pending, "ready").exists()) { "A restore is already pending" }
        check(pending.deleteRecursively() && pending.mkdirs())
        context.deleteDatabase(RESTORE_DB)
        val restored = context.getDatabasePath(RESTORE_DB)
        try {
            withTemporaryArchive(context) { archive ->
                val input = checkNotNull(context.contentResolver.openInputStream(uri))
                input.use { stream -> archive.outputStream().use { stream.copyTo(it) } }
                SQLiteDatabase.openDatabase(archive.path, phrase, null, SQLiteDatabase.OPEN_READWRITE, null).use { backup ->
                    verify(backup)
                    val paths = backup.rawQuery("SELECT DISTINCT path FROM $BACKUP_TABLE", emptyArray<String>()).use {
                        buildList { while (it.moveToNext()) add(it.getString(0)) }
                    }
                    for (path in paths) restoreFile(backup, pending, path)
                    backup.execSQL("DROP TABLE $BACKUP_TABLE")
                }
                val password = EncryptedJournalDatabase.password(context)
                SQLiteDatabase.openOrCreateDatabase(restored, password, null, null).use { destination ->
                    copyDatabaseInto(destination, archive, phrase)
                    verify(destination)
                }
                EncryptedJournalDatabase.room(context, RESTORE_DB, password).useJournal { room ->
                    val sqlite = room.openHelper.writableDatabase
                    sqlite.query("PRAGMA wal_checkpoint(TRUNCATE)").use {
                        check(it.moveToFirst() && it.getInt(0) == 0)
                    }
                    sqlite.query("PRAGMA foreign_key_check").use { check(!it.moveToFirst()) }
                    sqlite.query(PHOTO_REFS).use {
                        while (it.moveToNext()) {
                            val name = it.getString(0)
                            check(photo.matches(name) && File(pending, "journal-images/durable/$name").isFile)
                        }
                    }
                }
            }
            FileOutputStream(File(pending, "ready")).use { it.fd.sync() }
        } catch (error: Exception) {
            context.deleteDatabase(RESTORE_DB)
            pending.deleteRecursively()
            throw error
        }
    }

    @Synchronized
    fun installPendingRestore(context: Context) {
        val pending = pendingDirectory(context)
        val marker = File(pending, "ready")
        if (!marker.exists()) return
        val restored = context.getDatabasePath(RESTORE_DB)
        val target = context.getDatabasePath(EncryptedJournalDatabase.ENCRYPTED)
        if (restored.exists()) {
            files(pending).forEach { source ->
                val destination = File(context.filesDir, source.relativeTo(pending).invariantSeparatorsPath)
                check(destination.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
                Files.move(source.toPath(), destination.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
            }
            // The live database was empty when restore was prepared. Its sidecars belong to that database.
            for (suffix in listOf("-wal", "-shm", "-journal")) {
                Files.deleteIfExists(File(target.path + suffix).toPath())
            }
            Files.move(restored.toPath(), target.toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        }
        check(target.isFile)
        check(marker.delete())
        pending.deleteRecursively()
    }

    private fun copyDatabaseInto(destination: SQLiteDatabase, source: File, password: String) {
        destination.execSQL("ATTACH DATABASE ? AS source KEY ?", arrayOf(source.path, password))
        val version = destination.rawQuery("PRAGMA source.user_version", emptyArray<String>()).use {
            check(it.moveToFirst())
            it.getInt(0).also { version -> check(version in 1..7) }
        }
        destination.rawQuery("SELECT sqlcipher_export('main', 'source')", emptyArray<String>()).use {
            check(it.moveToFirst())
        }
        destination.execSQL("PRAGMA user_version = $version")
        destination.execSQL("DETACH DATABASE source")
    }

    private fun verify(database: SQLiteDatabase) {
        database.rawQuery("PRAGMA integrity_check", emptyArray<String>()).use {
            check(it.moveToFirst() && it.getString(0) == "ok") { "Journal database failed verification" }
        }
    }

    private fun restoreFile(backup: SQLiteDatabase, pending: File, path: String) {
        val label = label(path)
        val clear = java.io.ByteArrayOutputStream()
        backup.rawQuery("SELECT part, payload FROM $BACKUP_TABLE WHERE path = ? ORDER BY part", arrayOf(path)).use {
            var part = 0
            while (it.moveToNext()) {
                val chunk = it.getBlob(1)
                try {
                    check(it.getInt(0) == part++ && chunk.size in 1..CHUNK_SIZE)
                    check(clear.size() + chunk.size <= MAX_FILE_BYTES)
                    clear.write(chunk)
                } finally {
                    chunk.fill(0)
                }
            }
        }
        val bytes = clear.toByteArray()
        try {
            check(bytes.isNotEmpty())
            val file = File(pending, path)
            check(file.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
            FileOutputStream(file).use {
                it.write(JournalFileCipher.encrypt(label, bytes))
                it.fd.sync()
            }
        } finally {
            bytes.fill(0)
        }
    }

    private fun label(path: String): String {
        val root = path.substringBeforeLast('/')
        val name = path.substringAfterLast('/')
        if (root == "writing-drafts" && draft.matches(name)) return name.removeSuffix(".enc")
        require(root in roots.take(2) && photo.matches(name)) { "Unknown backup file path" }
        return "photo/$name"
    }

    private fun files(root: File): Sequence<File> = roots.asSequence().flatMap { directory ->
        File(root, directory).listFiles().orEmpty().asSequence().filter {
            it.isFile && (if (directory == "writing-drafts") draft else photo).matches(it.name)
        }
    }

    private fun pendingDirectory(context: Context) = File(context.noBackupFilesDir, "journal-restore")

    private inline fun withTemporaryArchive(context: Context, use: (File) -> Unit) {
        val archive = File.createTempFile("journal-backup-", ".db", context.cacheDir)
        try {
            use(archive)
        } finally {
            android.database.sqlite.SQLiteDatabase.deleteDatabase(archive)
        }
    }
}
