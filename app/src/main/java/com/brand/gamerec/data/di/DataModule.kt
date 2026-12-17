package com.brand.gamerec.data.di

import android.content.Context
import androidx.room.Room
import com.brand.gamerec.data.local.CapturaDatabase
import com.brand.gamerec.data.local.EditorDraftDao
import com.brand.gamerec.data.local.RecordingDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    @Provides
    @Singleton
    fun provideCapturaDatabase(
        @ApplicationContext context: Context
    ): CapturaDatabase = Room.databaseBuilder(
        context,
        CapturaDatabase::class.java,
        "captura.db"
    )
        .addMigrations(
            CapturaDatabase.MIGRATION_2_3,
            CapturaDatabase.MIGRATION_3_4,
            CapturaDatabase.MIGRATION_4_5
        )
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()

    @Provides
    fun provideRecordingDao(database: CapturaDatabase): RecordingDao = database.recordingDao()

    @Provides
    fun provideEditorDraftDao(database: CapturaDatabase): EditorDraftDao = database.editorDraftDao()
}
