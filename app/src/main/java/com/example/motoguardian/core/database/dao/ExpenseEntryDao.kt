package com.example.motoguardian.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.motoguardian.core.database.entity.ExpenseEntry
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseEntryDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertExpenseEntry(expenseEntry: ExpenseEntry)

    @Update
    suspend fun updateExpenseEntry(expenseEntry: ExpenseEntry)

    @Query("SELECT * FROM expense_entries ORDER BY date DESC")
    fun getAllExpenseEntries(): Flow<List<ExpenseEntry>>

    @Query("SELECT * FROM expense_entries")
    suspend fun getAllExpenseEntriesList(): List<ExpenseEntry>

    @Query("DELETE FROM expense_entries")
    suspend fun clearAllExpenseEntries()

    @Delete
    suspend fun deleteExpenseEntry(expenseEntry: ExpenseEntry)

}
