package com.example.services

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.example.data.remote.LifeTrackRepository
import com.example.utils.DeviceStatusHelper
import com.google.firebase.Firebase
import com.google.firebase.auth.auth

class SyncWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val uid = Firebase.auth.currentUser?.uid ?: return Result.success()
        if (!DeviceStatusHelper.isOnline(applicationContext)) return Result.retry()

        val repository = LifeTrackRepository(applicationContext)
        val battery = DeviceStatusHelper.getBatterySnapshot(applicationContext)
        val res = repository.syncPendingRecords(
            userId = uid,
            batteryLevel = battery.percentage,
            charging = battery.charging,
            isOnline = true
        )
        return if (res.isSuccess) Result.success() else Result.retry()
    }
}
