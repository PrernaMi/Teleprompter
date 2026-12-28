package com.prernamittal.teleprompter.data

import kotlinx.coroutines.flow.Flow

/** Reading and changing the creator's scripts. */
class ScriptRepository(private val dao: ScriptDao, private val now: () -> Long = System::currentTimeMillis) {

    fun observeAll(): Flow<List<ScriptEntity>> = dao.observeAll()

    suspend fun get(id: Long): ScriptEntity? = dao.get(id)

    /** Adds a script and returns its id. */
    suspend fun create(title: String = "", text: String = ""): Long {
        val time = now()
        return dao.insert(ScriptEntity(title = title.trim(), text = text, createdAt = time, updatedAt = time))
    }

    suspend fun save(id: Long, title: String, text: String) {
        dao.updateContent(id, title.trim(), text, now())
    }

    suspend fun rename(id: Long, title: String) {
        dao.rename(id, title.trim(), now())
    }

    /** Copies a script and returns the id of the copy, or null when the script is gone. */
    suspend fun duplicate(id: Long): Long? {
        val original = dao.get(id) ?: return null
        return create(title = copyTitle(displayTitle(original.title)), text = original.text)
    }

    suspend fun delete(id: Long) {
        dao.delete(id)
    }

    companion object {
        const val UNTITLED = "Untitled script"

        fun displayTitle(title: String): String = title.ifBlank { UNTITLED }

        /** "Intro" becomes "Intro copy", and "Intro copy" becomes "Intro copy 2". */
        fun copyTitle(title: String): String {
            val numbered = Regex("^(.*) copy (\\d+)$").find(title)
            return when {
                numbered != null -> "${numbered.groupValues[1]} copy ${numbered.groupValues[2].toInt() + 1}"
                title.endsWith(" copy") -> "$title 2"
                else -> "$title copy"
            }
        }
    }
}
