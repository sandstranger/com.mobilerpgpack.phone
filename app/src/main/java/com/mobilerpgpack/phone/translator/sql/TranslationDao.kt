package com.mobilerpgpack.phone.translator.sql

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import com.mobilerpgpack.phone.engine.EngineTypes
import com.mobilerpgpack.phone.translator.models.TranslationType
import com.mobilerpgpack.phone.translator.sql.TranslationEntry

@Dao
interface TranslationDao {

    @Query("SELECT value FROM translations WHERE `key` = :key AND lang = :lang LIMIT 1")
    suspend fun getTranslation(key: String, lang: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTranslation(translation: TranslationEntry)

    @Query("SELECT * FROM translations")
    suspend fun getAllTranslations(): List<TranslationEntry>

    // only the rows asked for are read: a row of a model removed from the app (MLKit) threw while all were
    // read (no such TranslationType), in a coroutine: the app crashed when a game started
    @Query("SELECT * FROM translations WHERE lang = :lang AND engine = :engine AND translationModelType = :translationModelType")
    suspend fun getTranslations(lang: String, engine: EngineTypes,
                                translationModelType: TranslationType): List<TranslationEntry>

    @Upsert
    suspend fun upsertTranslation(translation: TranslationEntry)

    @Query("DELETE FROM translations WHERE `key` = :key AND lang = :lang")
    suspend fun deleteTranslation(key: String, lang: String)
}