package com.prernamittal.teleprompter.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ScriptDao {
    /** Newest edit first. */
    @Query("SELECT * FROM scripts ORDER BY updatedAt DESC, id DESC")
    fun observeAll(): Flow<List<ScriptEntity>>

    @Query("SELECT * FROM scripts WHERE id = :id")
    suspend fun get(id: Long): ScriptEntity?

    @Insert
    suspend fun insert(script: ScriptEntity): Long

    @Query("UPDATE scripts SET title = :title, text = :text, updatedAt = :updatedAt WHERE id = :id")
    suspend fun updateContent(id: Long, title: String, text: String, updatedAt: Long): Int

    @Query("UPDATE scripts SET title = :title, updatedAt = :updatedAt WHERE id = :id")
    suspend fun rename(id: Long, title: String, updatedAt: Long): Int

    @Query("DELETE FROM scripts WHERE id = :id")
    suspend fun delete(id: Long): Int

    @Query("SELECT COUNT(*) FROM scripts")
    suspend fun count(): Int
}

@Dao
interface RecordingDao {
    /** Newest first. */
    @Query("SELECT * FROM recordings ORDER BY createdAt DESC, id DESC")
    fun observeAll(): Flow<List<RecordingEntity>>

    @Query("SELECT * FROM recordings WHERE id = :id")
    suspend fun get(id: Long): RecordingEntity?

    @Insert
    suspend fun insert(recording: RecordingEntity): Long

    @Query("UPDATE recordings SET fileUri = :fileUri WHERE id = :id")
    suspend fun updateFileUri(id: Long, fileUri: String): Int

    @Query("DELETE FROM recordings WHERE id = :id")
    suspend fun delete(id: Long): Int
}
