package com.brand.screenrec.core.di

import com.brand.screenrec.core.permissions.AndroidPermissionSystemChecker
import com.brand.screenrec.core.permissions.DefaultPermissionManager
import com.brand.screenrec.core.permissions.PermissionManager
import com.brand.screenrec.core.permissions.PermissionSystemChecker
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class PermissionModule {

    @Binds
    @Singleton
    abstract fun bindPermissionSystemChecker(
        impl: AndroidPermissionSystemChecker
    ): PermissionSystemChecker

    @Binds
    @Singleton
    abstract fun bindPermissionManager(
        impl: DefaultPermissionManager
    ): PermissionManager
}
