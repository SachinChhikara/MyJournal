package com.myjournal.data

import android.content.Context
import android.util.AtomicFile
import java.io.File
import java.io.FileNotFoundException
import java.time.LocalDate
import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

data class WritingDraft(
    val date: LocalDate = LocalDate.now(),
    val title: String = "",
    val body: String = "",
    val notebookId: String? = null,
    val pages: List<StagedPage> = emptyList(),
    val coverArt: String? = null,
    val coverPhoto: StagedPage? = null,
    val updatedAt: Long = System.currentTimeMillis(),
    val id: String = UUID.randomUUID().toString()
) {
    val hasContent get() = title.isNotBlank() || body.isNotBlank() || pages.isNotEmpty() || coverArt != null || coverPhoto != null
}

class DraftRepository(context: Context) {
    private val dir = File(context.filesDir, "writing-drafts").also { it.mkdirs() }

    @Synchronized fun loadNew(): WritingDraft? = read("new")?.let { json ->
        val pages = json.optJSONArray("pages") ?: JSONArray()
        WritingDraft(
            date = runCatching { LocalDate.parse(json.getString("date")) }.getOrDefault(LocalDate.now()),
            id = json.optString("id").takeIf { it.isNotEmpty() } ?: UUID.randomUUID().toString(),
            title = json.optString("title"), body = json.optString("body"),
            notebookId = json.optString("notebookId").takeIf { it.isNotEmpty() },
            coverArt = json.optString("coverArt").takeIf { it.isNotEmpty() },
            coverPhoto = json.optJSONObject("coverPhoto")?.let { page -> runCatching {
                StagedPage(page.getString("id"), page.getString("original"), page.getString("image"),
                    page.getString("thumbnail"), page.getInt("width"), page.getInt("height"), page.getString("source"))
            }.getOrNull() },
            pages = (0 until pages.length()).mapNotNull { index ->
                runCatching {
                    val page = pages.getJSONObject(index)
                    StagedPage(page.getString("id"), page.getString("original"), page.getString("image"),
                        page.getString("thumbnail"), page.getInt("width"), page.getInt("height"), page.getString("source"))
                }.getOrNull()
            },
            updatedAt = json.optLong("updatedAt")
        )
    }

    @Synchronized fun saveNew(draft: WritingDraft) {
        if (!draft.hasContent) { clearNew(); return }
        val pages = JSONArray().apply { draft.pages.forEach { page ->
            put(JSONObject().put("id", page.id).put("original", page.original).put("image", page.image)
                .put("thumbnail", page.thumbnail).put("width", page.width).put("height", page.height).put("source", page.source))
        } }
        write("new", JSONObject().put("id", draft.id).put("date", draft.date.toString()).put("title", draft.title)
            .put("body", draft.body).put("notebookId", draft.notebookId ?: "")
            .put("pages", pages).put("coverArt", draft.coverArt ?: "")
            .put("coverPhoto", draft.coverPhoto?.let { page ->
                JSONObject().put("id", page.id).put("original", page.original).put("image", page.image)
                    .put("thumbnail", page.thumbnail).put("width", page.width).put("height", page.height).put("source", page.source)
            }).put("updatedAt", draft.updatedAt))
    }

    @Synchronized fun clearNew() = clear("new")

    @Synchronized fun loadEdit(id: String): Pair<String, String>? = read("entry-$id")?.let {
        it.optString("title") to it.optString("body")
    }

    @Synchronized fun saveEdit(id: String, title: String, body: String) {
        write("entry-$id", JSONObject().put("title", title).put("body", body)
            .put("updatedAt", System.currentTimeMillis()))
    }

    @Synchronized fun clearEdit(id: String) = clear("entry-$id")

    @Synchronized fun migratePlaintext() {
        val names = checkNotNull(dir.list()) { "Could not list journal drafts" }
        names.map { it.removeSuffix(".bak") }
            .filter { it.endsWith(".json") }
            .map { it.removeSuffix(".json") }
            .filter(draftName::matches)
            .distinct()
            .forEach { key -> read(key) }
    }

    private val draftName = Regex("new|entry-[0-9a-f-]{36}")

    private fun file(key: String, extension: String): AtomicFile {
        require(draftName.matches(key))
        return AtomicFile(File(dir, "$key.$extension"))
    }

    private fun clear(key: String) {
        file(key, "json").delete()
        file(key, "enc").delete()
    }

    private fun read(key: String): JSONObject? {
        val encrypted = readBytes(file(key, "enc"))
        val legacy = file(key, "json")
        if (encrypted != null) {
            val json = JSONObject(JournalFileCipher.decrypt(key, encrypted).toString(Charsets.UTF_8))
            legacy.delete()
            return json
        }
        val plaintext = readBytes(legacy) ?: return null
        val json = JSONObject(plaintext.toString(Charsets.UTF_8))
        write(key, json)
        check(readBytes(file(key, "enc"))?.let {
            JSONObject(JournalFileCipher.decrypt(key, it).toString(Charsets.UTF_8)).toString() == json.toString()
        } == true) { "Could not verify migrated draft" }
        legacy.delete()
        return json
    }

    private fun readBytes(file: AtomicFile): ByteArray? {
        return try {
            file.readFully()
        } catch (error: FileNotFoundException) {
            if (file.baseFile.exists() || File(file.baseFile.path + ".bak").exists()) throw error
            null
        }
    }

    private fun write(key: String, json: JSONObject) {
        val encrypted = JournalFileCipher.encrypt(key, json.toString().toByteArray(Charsets.UTF_8))
        val atomic = file(key, "enc")
        val stream = atomic.startWrite()
        try {
            stream.write(encrypted)
            atomic.finishWrite(stream)
        } catch (error: Exception) {
            atomic.failWrite(stream)
            throw error
        }
    }
}
