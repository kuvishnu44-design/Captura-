package com.brand.gamerec.recorder.di

import com.brand.gamerec.recorder.controller.DefaultRecorderController
import com.brand.gamerec.recorder.controller.RecorderController
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RecorderModule {

    @Binds
    @Singleton
    abstract fun bindRecorderController(
        impl: DefaultRecorderController
    ): RecorderController
}
