package com.example.motoguardian.core.database.dao

import androidx.room.*
import com.example.motoguardian.core.database.entity.GearItem
import com.example.motoguardian.core.database.entity.ProfileData
import kotlinx.coroutines.flow.Flow

@Dao
interface ProfileDao {
    // --- Profile Data ---
    @Query("SELECT * FROM profile_data WHERE id = 1")
    fun getProfileDataFlow(): Flow<ProfileData?>

    @Query("SELECT * FROM profile_data WHERE id = 1")
    suspend fun getProfileDataSync(): ProfileData?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProfileData(profileData: ProfileData)

    @Query("DELETE FROM profile_data")
    suspend fun clearProfileData()

    // --- Gear Locker ---
    @Query("SELECT * FROM gear_items")
    fun getAllGearItemsFlow(): Flow<List<GearItem>>

    @Query("SELECT * FROM gear_items")
    suspend fun getAllGearItemsSync(): List<GearItem>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGearItem(gearItem: GearItem)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllGearItems(items: List<GearItem>)

    @Query("DELETE FROM gear_items WHERE id = :itemId")
    suspend fun deleteGearItemById(itemId: String)

    @Query("DELETE FROM gear_items")
    suspend fun clearAllGearItems()
}