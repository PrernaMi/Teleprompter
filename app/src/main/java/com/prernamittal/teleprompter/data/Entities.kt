package com.prernamittal.teleprompter.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** A script the creator wrote or pasted. */
@Entity(tableName = "scripts")
data class ScriptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val text: String,
    val createdAt: Long,
    val updatedAt: Long
)

/**
 * A finished recording. [fileUri] is a file in the app's own storage until the video is saved to
 * the gallery, and the gallery's content address after that. Deleting a script keeps its recordings.
 */
@Entity(
    tableName = "recordings",
    foreignKeys = [
        ForeignKey(
            entity = ScriptEntity::class,
            parentColumns = ["id"],
            childColumns = ["scriptId"],
            onDelete = ForeignKey.SET_NULL
        )
    ],
    indices = [Index("scriptId")]
)
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val scriptId: Long?,
    @ColumnInfo(name = "fileUri") val fileUri: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val createdAt: Long
)
