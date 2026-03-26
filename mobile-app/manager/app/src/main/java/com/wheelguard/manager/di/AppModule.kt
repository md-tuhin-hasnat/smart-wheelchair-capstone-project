package com.wheelguard.manager.di

import android.content.Context
import androidx.room.Room
import com.wheelguard.manager.data.local.AppDatabase
import com.wheelguard.manager.data.local.PatientProfileDao
import com.wheelguard.manager.data.repository.PatientRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import javax.inject.Qualifier
import javax.inject.Singleton

@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class IoDispatcher

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideAppDatabase(@ApplicationContext context: Context): AppDatabase {
        return Room.databaseBuilder(
            context,
            AppDatabase::class.java,
            "wheelguard_database"
        ).build()
    }

    @Provides
    @Singleton
    fun providePatientProfileDao(database: AppDatabase): PatientProfileDao {
        return database.patientProfileDao()
    }

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @Singleton
    fun providePatientRepository(
        dao: PatientProfileDao,
        @IoDispatcher ioDispatcher: CoroutineDispatcher
    ): PatientRepository {
        return PatientRepository(dao, ioDispatcher)
    }
}
