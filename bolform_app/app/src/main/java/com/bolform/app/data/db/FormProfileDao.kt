package com.bolform.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.bolform.app.data.entity.FormProfile
import kotlinx.coroutines.flow.Flow

@Dao
interface FormProfileDao {
    @Query("SELECT * FROM form_profiles")
    fun getAllProfiles(): Flow<List<FormProfile>>

    @Query("SELECT * FROM form_profiles WHERE profileId = :profileId LIMIT 1")
    suspend fun getProfileById(profileId: String): FormProfile?

    @Query("SELECT * FROM form_profiles WHERE targetPackage = :packageName LIMIT 1")
    suspend fun getProfileByPackage(packageName: String): FormProfile?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(profile: FormProfile)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(profiles: List<FormProfile>)

    @Query("DELETE FROM form_profiles WHERE profileId = :profileId")
    suspend fun deleteById(profileId: String)

    @Query("DELETE FROM form_profiles WHERE targetPackage = :packageName AND profileId != :keepProfileId")
    suspend fun deleteDuplicatesForPackage(packageName: String, keepProfileId: String)
}
