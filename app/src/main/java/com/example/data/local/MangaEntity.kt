package com.example.data.local

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "manga_favorites")
data class MangaEntity(
    @PrimaryKey val url: String,
    val id: String,
    val title: String,
    val coverUrl: String,
    val description: String,
    val sourceId: String,
    val genres: String = "",
    val isFavorite: Boolean = true,
    val isNsfw: Boolean = false,
    val addedTimestamp: Long = System.currentTimeMillis(),
    val year: Int? = null,
    @ColumnInfo(defaultValue = "''") val originalLanguage: String = "",
    @ColumnInfo(defaultValue = "'Unknown'") val status: String = "Unknown",
    @ColumnInfo(defaultValue = "0") val isMarkedRead: Boolean = false,
    @ColumnInfo(defaultValue = "0") val markedReadAt: Long = 0L,
    @ColumnInfo(defaultValue = "0") val isNotInterested: Boolean = false,
    @ColumnInfo(defaultValue = "0") val notInterestedAt: Long = 0L
)

/**
 * Standard alias for the Room database Manga model.
 */
typealias Manga = MangaEntity
