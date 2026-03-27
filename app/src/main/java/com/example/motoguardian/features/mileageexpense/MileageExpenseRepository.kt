package com.example.motoguardian.features.mileageexpense

import com.example.motoguardian.core.database.dao.ExpenseEntryDao
import com.example.motoguardian.core.database.dao.FuelLogDao
import com.example.motoguardian.core.database.entity.ExpenseEntry
import com.example.motoguardian.core.database.entity.FuelLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class MileageExpenseRepository(private val fuelLogDao: FuelLogDao, private val expenseEntryDao: ExpenseEntryDao) {

    fun getAllFuelLogsStream(): Flow<List<FuelLog>> {
        return fuelLogDao.getFuelLogsOrderedByOdometer()
    }

    suspend fun calculateAverageMileage(): Double? = withContext(Dispatchers.IO) {
        val allFuelLogs = fuelLogDao.getFuelLogsOrderedByOdometerList()
        val fullTankLogs = allFuelLogs.filter { it.isFullTank }

        if (fullTankLogs.size < 2) {
            return@withContext null
        }

        val recentFullTankLog = fullTankLogs[0]
        val previousFullTankLog = fullTankLogs[1]

        val distance = recentFullTankLog.odometerReading - previousFullTankLog.odometerReading
        val fuelUsed = recentFullTankLog.fuelAdded

        if (fuelUsed <= 0) {
            return@withContext null
        }

        distance / fuelUsed
    }

    suspend fun deleteFuelLog(fuelLog: FuelLog) {
        withContext(Dispatchers.IO) {
            fuelLogDao.deleteFuelLog(fuelLog)
        }
    }

    suspend fun deleteExpenseEntry(expenseEntry: ExpenseEntry) {
        withContext(Dispatchers.IO) {
            expenseEntryDao.deleteExpenseEntry(expenseEntry)
        }
    }

    suspend fun updateFuelLog(fuelLog: FuelLog) {
        fuelLogDao.updateFuelLog(fuelLog)
    }

    suspend fun updateExpenseEntry(expenseEntry: ExpenseEntry) {
        expenseEntryDao.updateExpenseEntry(expenseEntry)
    }

    suspend fun addFuelLog(fuelLog: FuelLog) {
        fuelLogDao.insertFuelLog(fuelLog)
    }

    suspend fun addExpenseEntry(expenseEntry: ExpenseEntry) {
        expenseEntryDao.insertExpenseEntry(expenseEntry)
    }
}
