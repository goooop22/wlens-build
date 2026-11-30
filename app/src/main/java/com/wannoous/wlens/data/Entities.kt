package com.wannoous.wlens.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "screenshots")
data class Shot(
    @PrimaryKey val id: Long,           // MediaStore ID
    val uri: String,
    val name: String,
    val path: String,                   // RELATIVE_PATH
    val dateAdded: Long,                // epoch millis
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val text: String = "",
    val ocrDone: Boolean = false,
    val langFlags: Int = 0,             // 1=arabic, 2=english
    val category: String? = null,       // collection key, auto or manual
    val catManual: Boolean = false,     // user changed it: do not re-auto-assign
    val trashed: Boolean = false,
    val textSig: String = "",           // normalized text prefix (legacy)
    @ColumnInfo(defaultValue = "0") val starred: Boolean = false,
    @ColumnInfo(defaultValue = "") val phash: String = "",   // 256-bit difference hash, hex, for duplicate detection
    val catRule: String? = null,        // the custom-group rule that filed it, if any
    @ColumnInfo(defaultValue = "") val catRuleWords: String = ""   // the words that matched, for the "because of" card
)

@Entity(tableName = "collections")
data class Collection(
    @PrimaryKey val key: String,
    val nameAr: String,
    val nameEn: String,
    val custom: Boolean = false,
    @ColumnInfo(defaultValue = "") val keywords: String = "",   // newline-separated auto-filing rules (custom groups)
    @ColumnInfo(defaultValue = "0") val matchAll: Boolean = false,   // false: any word matches, true: all must
    @ColumnInfo(defaultValue = "1") val rulesOn: Boolean = true      // master switch: file new shots by these keywords
)

@Entity(tableName = "tags", primaryKeys = ["shotId", "tag"])
data class Tag(
    val shotId: Long,
    val tag: String
)
