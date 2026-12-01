package com.myjournal.data

import android.content.Context
import android.util.AtomicFile
import android.util.Base64
import androidx.room.Room
import java.io.File
import java.security.SecureRandom
import net.zetetic.database.sqlcipher.SQLiteDatabase
import net.zetetic.database.DatabaseErrorHandler
import net.zetetic.database.sqlcipher.SQLiteOpenHelper

internal object EncryptedJournalDatabase {
    private const val LEGACY = "journal.db"
    internal const val ENCRYPTED = "journal-encrypted.db"
    private const val COPYING = "journal-encrypted-copy.db"
    private const val KEY_LABEL = "database/key/v1"
    private val preserveCorruptDatabase = DatabaseErrorHandler { _, failure -> throw failure }

    @Synchronized
    fun open(context: Context): JournalDatabase {
        System.loadLibrary("sqlcipher")
        val old = context.getDatabasePath(LEGACY)
        val target = context.getDatabasePath(ENCRYPTED)
        check(target.parentFile?.let { it.isDirectory || it.mkdirs() } == true)
        val password = password(context)
        JournalBackup.installPendingRestore(context)

        if (old.exists() && !target.exists()) {
            val copying = context.getDatabasePath(COPYING)
            context.deleteDatabase(COPYING)
            copyPlaintext(old, copying, password)
            check(copying.renameTo(target)) { "Could not install the encrypted journal" }
        }
        val database = room(context, ENCRYPTED, password)
        try {
            val sqlite = database.openHelper.writableDatabase
            if (old.exists() || old.resolveSibling(LEGACY + "-wal").exists()) {
                sqlite.query("PRAGMA integrity_check").use {
                    check(it.moveToFirst() && it.getString(0) == "ok") { "Encrypted journal failed validation" }
                }
                check(context.deleteDatabase(LEGACY) || !old.exists()) { "Could not retire the plaintext journal" }
                for (name in listOf(LEGACY, "$LEGACY-wal", "$LEGACY-shm", "$LEGACY-journal")) {
                    check(!old.resolveSibling(name).exists()) { "Plaintext journal files remain" }
                }
            }
            return database
        } catch (error: Exception) {
            database.close()
            throw error
        }
    }

    internal fun room(context: Context, name: String, password: String): JournalDatabase =
        Room.databaseBuilder(context, JournalDatabase::class.java, name)
            .openHelperFactory { configuration ->
                val callback = configuration.callback
                // SQLCipher's default corruption handler deletes the damaged database.
                object : SQLiteOpenHelper(configuration.context, configuration.name,
                    password.toByteArray(Charsets.UTF_8), null, callback.version, -1,
                    preserveCorruptDatabase, null, false) {
                    override fun onConfigure(db: SQLiteDatabase) = callback.onConfigure(db)
                    override fun onCreate(db: SQLiteDatabase) = callback.onCreate(db)
                    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) =
                        callback.onUpgrade(db, oldVersion, newVersion)
                    override fun onDowngrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) =
                        callback.onDowngrade(db, oldVersion, newVersion)
                    override fun onOpen(db: SQLiteDatabase) = callback.onOpen(db)
                }
            }
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
            .build()

    internal fun password(context: Context): String {
        val keyFile = AtomicFile(File(context.noBackupFilesDir, "journal-database-key"))
        val key = loadKey(keyFile, context.getDatabasePath(ENCRYPTED).exists())
        return try {
            Base64.encodeToString(key, Base64.NO_WRAP)
        } finally {
            key.fill(0)
        }
    }

    private fun loadKey(file: AtomicFile, databaseExists: Boolean): ByteArray {
        if (file.baseFile.exists()) return JournalFileCipher.decrypt(KEY_LABEL, file.readFully())
        check(!databaseExists) { "The encrypted database key is missing" }
        val key = ByteArray(32).also(SecureRandom()::nextBytes)
        val wrapped = JournalFileCipher.encrypt(KEY_LABEL, key)
        val stream = file.startWrite()
        try {
            stream.write(wrapped)
            file.finishWrite(stream)
        } catch (error: Exception) {
            file.failWrite(stream)
            throw error
        }
        check(file.readFully().contentEquals(wrapped)) { "Could not save the encrypted database key" }
        return key
    }

    private fun copyPlaintext(source: File, destination: File, password: String) {
        SQLiteDatabase.openOrCreateDatabase(destination.path, password, null, null).use { database ->
            database.execSQL("ATTACH DATABASE ? AS legacy KEY ''", arrayOf(source.path))
            val version = database.rawQuery("PRAGMA legacy.user_version", null).use {
                check(it.moveToFirst())
                it.getInt(0).also { version -> check(version in 1..7) }
            }
            database.rawQuery("SELECT sqlcipher_export('main', 'legacy')", null).use {
                check(it.moveToFirst())
            }
            database.execSQL("PRAGMA user_version = $version")
            database.execSQL("DETACH DATABASE legacy")
            database.rawQuery("PRAGMA integrity_check", null).use {
                check(it.moveToFirst() && it.getString(0) == "ok")
            }
        }
    }
}

internal inline fun <T> JournalDatabase.useJournal(block: (JournalDatabase) -> T): T =
    try {
        block(this)
    } finally {
        close()
    }
