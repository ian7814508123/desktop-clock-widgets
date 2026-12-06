package com.linzin.linzindeskclock.worker

import android.content.Context
import android.util.Log
import androidx.glance.appwidget.updateAll
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.linzin.linzindeskclock.data.WeatherRepository
import com.linzin.linzindeskclock.widget.DeskClockGlanceWidget

class WeatherUpdateWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        return try {
            val repository = WeatherRepository(context)
            val weatherInfo = repository.getWeatherData()
            if (weatherInfo != null) {
                // Update Glance Widgets
                DeskClockGlanceWidget().updateAll(context)
                Log.d("WeatherUpdateWorker", "Weather updated successfully for widget: ${weatherInfo.cityName}, ${weatherInfo.currentTempC}°C")
            }
            Result.success()
        } catch (e: Exception) {
            Log.e("WeatherUpdateWorker", "Error executing weather update worker", e)
            Result.retry()
        }
    }
}
