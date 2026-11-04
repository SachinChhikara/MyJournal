package com.myjournal.data

import android.content.Context
import android.util.AtomicFile
import java.io.File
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

    @Synchronized fun clearNew() { AtomicFile(file("new")).delete() }

    @Synchronized fun loadEdit(id: String): Pair<String, String>? = read("entry-$id")?.let {
        it.optString("title") to it.optString("body")
    }

    @Synchronized fun saveEdit(id: String, title: String, body: String) {
        write("entry-$id", JSONObject().put("title", title).put("body", body)
            .put("updatedAt", System.currentTimeMillis()))
    }

    @Synchronized fun clearEdit(id: String) { AtomicFile(file("entry-$id")).delete() }

    private fun file(key: String): File {
        require(Regex("new|entry-[0-9a-f-]{36}").matches(key))
        return File(dir, "$key.json")
    }

    private fun read(key: String): JSONObject? = runCatching {
        val atomic = AtomicFile(file(key))
        JSONObject(atomic.openRead().bufferedReader().use { it.readText() })
    }.getOrNull()

    private fun write(key: String, json: JSONObject) {
        val atomic = AtomicFile(file(key))
        val stream = atomic.startWrite()
        try {
            stream.write(json.toString().toByteArray(Charsets.UTF_8))
            atomic.finishWrite(stream)
        } catch (error: Exception) {
            atomic.failWrite(stream)
            throw error
        }
    }
}
