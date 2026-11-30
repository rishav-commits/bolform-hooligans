package com.bolform.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.bolform.app.data.entity.Visit
import kotlinx.coroutines.flow.Flow

@Dao
interface VisitDao {
    @Query("SELECT * FROM visits ORDER BY createdAt DESC")
    fun getAllVisits(): Flow<List<Visit>>

    @Query("SELECT * FROM visits WHERE visitId = :visitId LIMIT 1")
    suspend fun getVisitById(visitId: String): Visit?

    @Query("SELECT * FROM visits WHERE householdId = :householdId ORDER BY createdAt DESC LIMIT 1")
    suspend fun getLatestVisitByHousehold(householdId: String): Visit?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdate(visit: Visit)

    @Update
    suspend fun update(visit: Visit)

    @Query("DELETE FROM visits WHERE visitId = :visitId")
    suspend fun deleteVisit(visitId: String)
}
