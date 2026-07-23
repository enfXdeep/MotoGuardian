package com.example.motoguardian.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.motoguardian.core.database.dao.*
import com.example.motoguardian.core.database.entity.*

@Database(
    entities = [
        FuelLog::class,
        ExpenseEntry::class,
        MaintenanceTask::class,
        OdometerReading::class,
        MaintenanceHistory::class,
        Ride::class,
        PlannedRide::class,
        RideSession::class,
        ProfileData::class,         // ← new
        GearItem::class             // ← new
    ],
    version = 17,                   // ← BUMPED to 17
    exportSchema = false
)
@TypeConverters(Converters::class, MaintenanceConverters::class)
abstract class AppDatabase : RoomDatabase() {

    abstract fun fuelLogDao(): FuelLogDao
    abstract fun expenseEntryDao(): ExpenseEntryDao
    abstract fun maintenanceDao(): MaintenanceDao
    abstract fun rideDao(): RideDao
    abstract fun plannedRideDao(): PlannedRideDao
    abstract fun rideSessionDao(): RideSessionDao
    abstract fun profileDao(): ProfileDao           // ← new

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        // ... existing migrations 3_4 through 12_13 ...
        val MIGRATION_3_4 = object : Migration(3, 4) { override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("ALTER TABLE maintenance_tasks ADD COLUMN category TEXT NOT NULL DEFAULT 'GENERAL'"); db.execSQL("ALTER TABLE maintenance_tasks ADD COLUMN reminderType TEXT NOT NULL DEFAULT 'KM_BASED'"); db.execSQL("ALTER TABLE maintenance_tasks ADD COLUMN targetDueDate INTEGER"); db.execSQL("ALTER TABLE maintenance_tasks ADD COLUMN dateInterval INTEGER"); db.execSQL("ALTER TABLE maintenance_tasks ADD COLUMN lastCompletedDate INTEGER") } }
        val MIGRATION_4_5 = object : Migration(4, 5) { override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("ALTER TABLE odometer_readings ADD COLUMN source TEXT NOT NULL DEFAULT 'Unknown'") } }
        val MIGRATION_5_6 = object : Migration(5, 6) { override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("DROP TABLE IF EXISTS reminders") } }
        val MIGRATION_6_7 = object : Migration(6, 7) { override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("ALTER TABLE fuel_logs ADD COLUMN is_full_tank INTEGER NOT NULL DEFAULT 0") } }
        val MIGRATION_7_8 = object : Migration(7, 8) { override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("UPDATE expense_entries SET category = 'OTHER' WHERE category = 'REPAIRS'") } }
        val MIGRATION_8_9 = object : Migration(8, 9) { override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("CREATE TABLE IF NOT EXISTS `rides` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startTimeMillis` INTEGER NOT NULL, `endTimeMillis` INTEGER NOT NULL, `distanceInKm` REAL NOT NULL, `maxSpeed` REAL NOT NULL, `averageSpeed` REAL NOT NULL, `routeJson` TEXT NOT NULL, `startAddress` TEXT, `endAddress` TEXT, `maintenanceWarningSnapshot` TEXT)") } }
        val MIGRATION_9_10 = object : Migration(9, 10) { override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("CREATE TABLE IF NOT EXISTS `planned_rides` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `startLocation` TEXT NOT NULL, `endLocation` TEXT NOT NULL, `rideDate` INTEGER NOT NULL, `notes` TEXT, `comfortIndex` TEXT, `weatherIcon` TEXT)") } }
        val MIGRATION_10_11 = object : Migration(10, 11) { override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("ALTER TABLE planned_rides ADD COLUMN totalDistance TEXT"); db.execSQL("ALTER TABLE planned_rides ADD COLUMN totalCost TEXT"); db.execSQL("ALTER TABLE planned_rides ADD COLUMN stopsJson TEXT"); db.execSQL("ALTER TABLE planned_rides ADD COLUMN polyline TEXT"); db.execSQL("ALTER TABLE planned_rides ADD COLUMN trafficStatus TEXT") } }
        val MIGRATION_11_12 = object : Migration(11, 12) { override fun migrate(db: SupportSQLiteDatabase) { } }
        val MIGRATION_12_13 = object : Migration(12, 13) { override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("CREATE TABLE IF NOT EXISTS `ride_sessions` (`id` TEXT PRIMARY KEY NOT NULL, `start_time` INTEGER NOT NULL, `end_time` INTEGER NOT NULL, `duration_minutes` REAL NOT NULL, `avg_speed_kmh` REAL NOT NULL, `max_speed_kmh` REAL NOT NULL, `speed_variance` REAL NOT NULL, `traffic_ratio` REAL NOT NULL, `idle_ratio` REAL NOT NULL, `trip_profile` TEXT NOT NULL, `samples_json` TEXT NOT NULL)"); db.execSQL("ALTER TABLE fuel_logs ADD COLUMN ride_session_id TEXT DEFAULT NULL"); db.execSQL("CREATE INDEX IF NOT EXISTS index_fuel_logs_ride_session_id ON fuel_logs(ride_session_id)") } }
        val MIGRATION_13_14 = object : Migration(13, 14) { override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("ALTER TABLE ride_sessions ADD COLUMN harsh_acceleration_count INTEGER NOT NULL DEFAULT 0") } }
        val MIGRATION_14_15 = object : Migration(14, 15) { override fun migrate(db: SupportSQLiteDatabase) { db.execSQL("ALTER TABLE ride_sessions ADD COLUMN distance_km REAL NOT NULL DEFAULT 0.0") } }

        val MIGRATION_15_16 = object : Migration(15, 16) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ride_sessions ADD COLUMN is_saved INTEGER NOT NULL DEFAULT 1")
            }
        }

        // ── NEW: MIGRATION 16 TO 17 ──────────────────────────────
        val MIGRATION_16_17 = object : Migration(16, 17) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS `profile_data` (`id` INTEGER NOT NULL, `riderName` TEXT NOT NULL, `riderLocation` TEXT NOT NULL, `bloodType` TEXT NOT NULL, `allergies` TEXT NOT NULL, `healthInsProvider` TEXT NOT NULL, `healthInsPolicy` TEXT NOT NULL, `bikePlate` TEXT NOT NULL, `bikeMakeModel` TEXT NOT NULL, `bikeNickname` TEXT NOT NULL, `bikeYear` TEXT NOT NULL, `engineCc` TEXT NOT NULL, `tankCapacity` TEXT NOT NULL, `bikeVin` TEXT NOT NULL, `bikeEngineNo` TEXT NOT NULL, `riderImageUri` TEXT, `bikeImageUri` TEXT, `ins1Company` TEXT NOT NULL, `ins1DocNum` TEXT NOT NULL, `ins1Expiry` INTEGER, `ins3Company` TEXT NOT NULL, `ins3DocNum` TEXT NOT NULL, `ins3Expiry` INTEGER, `pucDocNum` TEXT NOT NULL, `pucExpiry` INTEGER, `rcDocNum` TEXT NOT NULL, `rcExpiry` INTEGER, `licenseDocNum` TEXT NOT NULL, `licenseExpiry` INTEGER, PRIMARY KEY(`id`))")
                db.execSQL("CREATE TABLE IF NOT EXISTS `gear_items` (`id` TEXT NOT NULL, `name` TEXT NOT NULL, `type` TEXT NOT NULL, `purchaseYear` TEXT NOT NULL, PRIMARY KEY(`id`))")
            }
        }

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "motoguardian_database"
                )
                    .addMigrations(
                        MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6,
                        MIGRATION_6_7, MIGRATION_7_8, MIGRATION_8_9,
                        MIGRATION_9_10, MIGRATION_10_11, MIGRATION_11_12,
                        MIGRATION_12_13, MIGRATION_13_14, MIGRATION_14_15,
                        MIGRATION_15_16, MIGRATION_16_17 // ← Added new migration here
                    )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}