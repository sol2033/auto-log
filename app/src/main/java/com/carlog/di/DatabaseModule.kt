package com.carlog.di

import android.content.Context
import androidx.room.Room
import com.carlog.data.local.CarLogDatabase
import com.carlog.data.local.MIGRATION_7_8
import com.carlog.data.local.MIGRATION_8_9
import com.carlog.data.local.MIGRATION_9_10
import com.carlog.data.local.MIGRATION_10_11
import com.carlog.data.local.MIGRATION_11_12
import com.carlog.data.local.MIGRATION_12_13
import com.carlog.data.local.MIGRATION_13_14
import com.carlog.data.local.MIGRATION_14_15
import com.carlog.data.local.MIGRATION_15_16
import com.carlog.data.local.MIGRATION_16_17
import com.carlog.data.local.MIGRATION_17_18
import com.carlog.data.local.MIGRATION_18_19
import com.carlog.data.local.MIGRATION_19_20
import com.carlog.data.local.MIGRATION_20_21
import com.carlog.data.local.MIGRATION_21_22
import com.carlog.data.local.MIGRATION_22_23
import com.carlog.data.local.MIGRATION_23_24
import com.carlog.data.local.MIGRATION_24_25
import com.carlog.data.local.MIGRATION_25_26
import com.carlog.data.local.MIGRATION_26_27
import com.carlog.data.local.MIGRATION_27_28
import com.carlog.data.local.MIGRATION_28_29
import com.carlog.data.local.MIGRATION_29_30
import com.carlog.data.local.MIGRATION_30_31
import com.carlog.data.local.dao.AccidentDao
import com.carlog.data.local.dao.BreakdownDao
import com.carlog.data.local.DbTransaction
import com.carlog.data.local.RoomDbTransaction
import com.carlog.data.local.dao.CarDao
import com.carlog.data.local.dao.CarValuationDao
import com.carlog.data.local.dao.CarDocumentDao
import com.carlog.data.local.dao.ConsumableDao
import com.carlog.data.local.dao.ExpenseDao
import com.carlog.data.local.dao.FineDao
import com.carlog.data.local.dao.NameSuggestionDao
import com.carlog.data.local.dao.OilTopUpDao
import com.carlog.data.local.dao.PartDao
import com.carlog.data.local.dao.RefuelingDao
import com.carlog.data.local.dao.TollPaymentDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    
    @Provides
    @Singleton
    fun provideCarLogDatabase(
        @ApplicationContext context: Context
    ): CarLogDatabase {
        return Room.databaseBuilder(
            context,
            CarLogDatabase::class.java,
            CarLogDatabase.DATABASE_NAME
        )
            .addMigrations(MIGRATION_7_8, MIGRATION_8_9, MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12, MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15, MIGRATION_15_16, MIGRATION_16_17, MIGRATION_17_18, MIGRATION_18_19, MIGRATION_19_20, MIGRATION_20_21, MIGRATION_21_22, MIGRATION_22_23, MIGRATION_23_24, MIGRATION_24_25, MIGRATION_25_26, MIGRATION_26_27, MIGRATION_27_28, MIGRATION_28_29, MIGRATION_29_30, MIGRATION_30_31)
            .fallbackToDestructiveMigrationFrom(1, 2, 3, 4, 5, 6)
            .build()
    }
    
    @Provides
    @Singleton
    fun provideCarDao(database: CarLogDatabase): CarDao {
        return database.carDao()
    }
    
    @Provides
    @Singleton
    fun provideDbTransaction(database: CarLogDatabase): DbTransaction = RoomDbTransaction(database)

    @Provides
    @Singleton
    fun providePartDao(database: CarLogDatabase): PartDao {
        return database.partDao()
    }
    
    @Provides
    @Singleton
    fun provideBreakdownDao(database: CarLogDatabase): BreakdownDao {
        return database.breakdownDao()
    }
    
    @Provides
    @Singleton
    fun provideAccidentDao(database: CarLogDatabase): AccidentDao {
        return database.accidentDao()
    }
    
    @Provides
    @Singleton
    fun provideConsumableDao(database: CarLogDatabase): ConsumableDao {
        return database.consumableDao()
    }
    
    @Provides
    @Singleton
    fun provideRefuelingDao(database: CarLogDatabase): RefuelingDao {
        return database.refuelingDao()
    }
    
    @Provides
    @Singleton
    fun provideExpenseDao(database: CarLogDatabase): ExpenseDao {
        return database.expenseDao()
    }

    @Provides
    @Singleton
    fun provideCarDocumentDao(database: CarLogDatabase): CarDocumentDao {
        return database.carDocumentDao()
    }

    @Provides
    @Singleton
    fun provideFineDao(database: CarLogDatabase): FineDao {
        return database.fineDao()
    }

    @Provides
    @Singleton
    fun provideOilTopUpDao(database: CarLogDatabase): OilTopUpDao {
        return database.oilTopUpDao()
    }

    @Provides
    @Singleton
    fun provideTollPaymentDao(database: CarLogDatabase): TollPaymentDao {
        return database.tollPaymentDao()
    }

    @Provides
    @Singleton
    fun provideCarValuationDao(database: CarLogDatabase): CarValuationDao {
        return database.carValuationDao()
    }

    @Provides
    @Singleton
    fun provideNameSuggestionDao(database: CarLogDatabase): NameSuggestionDao {
        return database.nameSuggestionDao()
    }
}
