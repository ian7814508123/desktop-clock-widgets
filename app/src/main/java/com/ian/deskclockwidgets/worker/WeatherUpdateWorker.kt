package com.ian.deskclockwidgets.worker

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.ian.deskclockwidgets.data.WeatherRepository
import com.ian.deskclockwidgets.widget.DeskClockGlanceWidget
import java.util.concurrent.TimeUnit

class WeatherUpdateWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    companion object {
        private const val PERIODIC_WORK_NAME = "desk_clock_weather_periodic"
        private const val ONETIME_WORK_NAME = "desk_clock_weather_onetime"

        fun schedulePeriodic(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = PeriodicWorkRequestBuilder<WeatherUpdateWorker>(30, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun enqueueOneTime(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val request = OneTimeWorkRequestBuilder<WeatherUpdateWorker>()
                .setConstraints(constraints)
                .build()
            WorkManager.getInstance(context).enqueueUniqueWork(
                ONETIME_WORK_NAME,
                ExistingWorkPolicy.REPLACE,
                request
            )
        }

        fun cancelPeriodic(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(PERIODIC_WORK_NAME)
        }
    }

    override suspend fun doWork(): Result {
        return try {
            val repository = WeatherRepository(context)
            val weatherInfo = repository.getWeatherData()
            DeskClockGlanceWidget().updateAll(context)
            com.ian.deskclockwidgets.widget.WidgetClockScheduler.rescheduleIfActive(context)
            if (weatherInfo != null) {
                Log.d("WeatherUpdateWorker", "Weather updated: ${weatherInfo.cityName}, ${weatherInfo.currentTempC}°C")
            }
            Result.success()
        } catch (e: Exception) {
            Log.e("WeatherUpdateWorker", "Error executing weather update worker", e)
            Result.retry()
        }
    }
}
