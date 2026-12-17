package com.brand.screenrec.data.di

import android.content.Context
import androidx.room.Room
import com.brand.screenrec.data.local.CapturaDatabase
import com.brand.screenrec.data.local.EditorDraftDao
import com.brand.screenrec.data.local.RecordingDao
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
            CapturaDatabase.MIGRATION_4_5,
            CapturaDatabase.MIGRATION_5_6
        )
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()

    @Provides
    fun provideRecordingDao(database: CapturaDatabase): RecordingDao = database.recordingDao()

    @Provides
    fun provideEditorDraftDao(database: CapturaDatabase): EditorDraftDao = database.editorDraftDao()
}
