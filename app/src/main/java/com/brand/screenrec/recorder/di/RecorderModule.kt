package com.brand.screenrec.recorder.di

import com.brand.screenrec.recorder.controller.DefaultRecorderController
import com.brand.screenrec.recorder.controller.RecorderController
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
