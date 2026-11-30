package dev.waypoint.core.database.di

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.waypoint.core.database.reference.ReferenceDao
import dev.waypoint.core.database.reference.ReferenceDatabase
import dev.waypoint.core.database.user.UserMigrations
import dev.waypoint.core.database.user.WaypointDatabase
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
internal object DatabaseModule {

    @Provides @Singleton
    fun userDatabase(@ApplicationContext context: Context): WaypointDatabase =
        Room.databaseBuilder(context, WaypointDatabase::class.java, WaypointDatabase.NAME)
            .addMigrations(*UserMigrations.ALL)
            .build()

    @Provides @Singleton
    fun referenceDatabase(@ApplicationContext context: Context): ReferenceDatabase =
        Room.databaseBuilder(context, ReferenceDatabase::class.java, ReferenceDatabase.NAME)
            .createFromAsset(ReferenceDatabase.ASSET)
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()

    @Provides fun flightDao(db: WaypointDatabase) = db.flightDao()
    @Provides fun eventDao(db: WaypointDatabase) = db.eventDao()
    @Provides fun bookingDao(db: WaypointDatabase) = db.bookingDao()
    @Provides fun tripDao(db: WaypointDatabase) = db.tripDao()
    @Provides fun apiCallLogDao(db: WaypointDatabase) = db.apiCallLogDao()
    @Provides fun profileDao(db: WaypointDatabase) = db.profileDao()
    @Provides fun stayDao(db: WaypointDatabase) = db.stayDao()
    @Provides fun planDao(db: WaypointDatabase) = db.planDao()
    @Provides fun documentDao(db: WaypointDatabase) = db.documentDao()
    @Provides fun checklistDao(db: WaypointDatabase) = db.checklistDao()
    @Provides fun referenceDao(db: ReferenceDatabase): ReferenceDao = db.referenceDao()
}
