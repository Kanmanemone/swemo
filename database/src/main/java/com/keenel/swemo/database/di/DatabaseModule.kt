package com.keenel.swemo.database.di

import android.content.Context
import androidx.room.Room
import com.keenel.swemo.database.SwemoDatabase
import com.keenel.swemo.database.MIGRATION_1_2
import com.keenel.swemo.database.dao.CategoryDao
import com.keenel.swemo.database.dao.MemoDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object DatabaseModule {

    @Provides
    @Singleton
    fun provideSwemoDatabase(
        @ApplicationContext context: Context
    ): SwemoDatabase = Room.databaseBuilder(
        context,
        SwemoDatabase::class.java,
        "swemo-database"
    ).addMigrations(MIGRATION_1_2).build()

    @Provides
    fun provideCategoryDao(
        database: SwemoDatabase
    ): CategoryDao = database.categoryDao()

    @Provides
    fun provideMemoDao(
        database: SwemoDatabase
    ): MemoDao = database.memoDao()
}
