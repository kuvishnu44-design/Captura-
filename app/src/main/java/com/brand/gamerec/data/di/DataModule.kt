package com.brand.gamerec.data.di

import android.content.Context
import androidx.room.Room
import com.brand.gamerec.data.local.CapturaDatabase
import com.brand.gamerec.data.local.GameProfileDao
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
        .addMigrations(CapturaDatabase.MIGRATION_2_3)
        .fallbackToDestructiveMigration(dropAllTables = true)
        .build()

    @Provides
    fun provideRecordingDao(database: CapturaDatabase): RecordingDao = database.recordingDao()

    @Provides
    fun provideGameProfileDao(database: CapturaDatabase): GameProfileDao = database.gameProfileDao()
}
