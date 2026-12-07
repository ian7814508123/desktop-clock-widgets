package com.linzin.linzindeskclock.data

import android.content.Context
import android.location.Geocoder
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.util.Log
import com.linzin.linzindeskclock.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class HourlyWeather(
    val hourOfDay: Int,
    val tempC: Float,
    val weatherCode: Int
)

data class WeatherInfo(
    val cityName: String,
    val currentTempC: Float,
    val currentWeatherCode: Int,
    val hourlyList: List<HourlyWeather>
)

class WeatherRepository(private val context: Context) {

    companion object {
        private const val CACHE_PREFS = "desk_clock_weather_cache"
        private const val KEY_CACHE_JSON = "cached_weather_json"
        private const val KEY_CACHE_TS = "cached_weather_ts"
    }

    /**
     * 同步讀取最近一次快取的天氣資訊（供 Glance Widget 即時渲染用）
     */
    fun getCachedWeather(): WeatherInfo? {
        val prefs = context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_CACHE_JSON, null) ?: return null
        return try {
            val obj = JSONObject(raw)
            val hourlyArr = obj.optJSONArray("hourly") ?: JSONArray()
            val hourlyList = buildList {
                for (i in 0 until hourlyArr.length()) {
                    val h = hourlyArr.optJSONObject(i) ?: continue
                    add(
                        HourlyWeather(
                            hourOfDay = h.optInt("hour", 0),
                            tempC = h.optDouble("temp", 0.0).toFloat(),
                            weatherCode = h.optInt("code", 0)
                        )
                    )
                }
            }
            WeatherInfo(
                cityName = obj.optString("city", ""),
                currentTempC = obj.optDouble("temp", 0.0).toFloat(),
                currentWeatherCode = obj.optInt("code", 0),
                hourlyList = hourlyList
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveWeatherCache(info: WeatherInfo) {
        try {
            val hourlyArr = JSONArray()
            info.hourlyList.forEach { h ->
                hourlyArr.put(
                    JSONObject().apply {
                        put("hour", h.hourOfDay)
                        put("temp", h.tempC.toDouble())
                        put("code", h.weatherCode)
                    }
                )
            }
            val root = JSONObject().apply {
                put("city", info.cityName)
                put("temp", info.currentTempC.toDouble())
                put("code", info.currentWeatherCode)
                put("hourly", hourlyArr)
            }
            context.getSharedPreferences(CACHE_PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY_CACHE_JSON, root.toString())
                .putLong(KEY_CACHE_TS, System.currentTimeMillis())
                .apply()
        } catch (_: Exception) {
        }
    }

    suspend fun getWeatherData(defaultCityName: String = "Taipei"): WeatherInfo? =
        withContext(Dispatchers.IO) {
            try {
                val prefs = context.getSharedPreferences("desk_clock_prefs", Context.MODE_PRIVATE)
                val location = fetchBestLocation(context)

                var lat: Double? = null
                var lon: Double? = null
                var detectedCity: String? = null

                if (location != null && isValidLocation(location)) {
                    lat = location.latitude
                    lon = location.longitude
                    prefs.edit()
                        .putString("pref_last_valid_lat", lat.toString())
                        .putString("pref_last_valid_lon", lon.toString())
                        .apply()
                } else {
                    val savedLat = prefs.getString("pref_last_valid_lat", null)?.toDoubleOrNull()
                    val savedLon = prefs.getString("pref_last_valid_lon", null)?.toDoubleOrNull()
                    if (savedLat != null && savedLon != null) {
                        lat = savedLat
                        lon = savedLon
                    } else {
                        val ipLoc = fetchIpLocationFallback()
                        if (ipLoc != null) {
                            lat = ipLoc.first
                            lon = ipLoc.second
                            detectedCity = ipLoc.third
                        }
                    }
                }

                val finalLat = lat ?: 24.838
                val finalLon = lon ?: 121.017

                try {
                    val geocoder = Geocoder(context, Locale.getDefault())
                    @Suppress("DEPRECATION")
                    val addresses = geocoder.getFromLocation(finalLat, finalLon, 1)
                    if (!addresses.isNullOrEmpty()) {
                        val addr = addresses[0]
                        val geoCity = addr.locality
                            ?: addr.subAdminArea
                            ?: addr.subLocality
                        if (!geoCity.isNullOrBlank()) {
                            detectedCity = geoCity.trim()
                        }
                    }
                } catch (_: Exception) {
                }

                if (detectedCity.isNullOrBlank()) {
                    detectedCity = fetchCityNameFallback(finalLat, finalLon, Locale.getDefault().toLanguageTag())
                }

                val finalCityName = detectedCity?.takeIf { it.isNotBlank() } ?: defaultCityName
                fetchOpenMeteoWeather(finalLat, finalLon, finalCityName)?.also { info ->
                    saveWeatherCache(info)
                }
            } catch (e: Exception) {
                Log.e("WeatherRepository", "Failed to get weather data", e)
                null
            }
        }

    private fun isValidLocation(location: Location): Boolean {
        return location.latitude != 0.0 && location.longitude != 0.0
    }

    private fun fetchBestLocation(context: Context): Location? {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
        var bestLocation: Location? = null

        try {
            val providers = lm.getProviders(true)
            for (provider in providers) {
                val loc = try {
                    lm.getLastKnownLocation(provider)
                } catch (_: SecurityException) {
                    null
                }
                if (loc != null && isValidLocation(loc)) {
                    if (bestLocation == null || loc.accuracy < bestLocation.accuracy) {
                        bestLocation = loc
                    }
                }
            }

            if (bestLocation == null) {
                val listener = object : LocationListener {
                    override fun onLocationChanged(location: Location) {}
                    @Deprecated("Deprecated in Java")
                    override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
                    override fun onProviderEnabled(provider: String) {}
                    override fun onProviderDisabled(provider: String) {}
                }
                for (provider in providers) {
                    try {
                        lm.requestSingleUpdate(provider, listener, context.mainLooper)
                    } catch (_: SecurityException) {
                    } catch (_: Exception) {
                    }
                }
            }
        } catch (_: Exception) {
        }
        return bestLocation
    }

    private fun fetchIpLocationFallback(): Triple<Double, Double, String?>? {
        return try {
            val conn = (URL("http://ip-api.com/json/?fields=status,city,lat,lon").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 5000
                readTimeout = 5000
                connect()
            }
            val text = conn.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(text)
            if (json.optString("status") == "success") {
                val lat = json.getDouble("lat")
                val lon = json.getDouble("lon")
                val city = json.optString("city", "").trim().takeIf { it.isNotBlank() }
                Triple(lat, lon, city)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun fetchCityNameFallback(lat: Double, lon: Double, languageTag: String): String? {
        return try {
            val urlStr = "https://api.bigdatacloud.net/data/reverse-geocode-client?latitude=$lat&longitude=$lon&localityLanguage=$languageTag"
            val connection = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 6000
                connect()
            }
            val responseText = connection.inputStream.bufferedReader().use { it.readText() }
            val json = JSONObject(responseText)
            val directCity = listOf(
                json.optString("locality", "").trim(),
                json.optString("city", "").trim()
            ).firstOrNull { it.isNotBlank() }
            directCity
        } catch (_: Exception) {
            null
        }
    }

    private suspend fun fetchOpenMeteoWeather(lat: Double, lon: Double, cityName: String): WeatherInfo? =
        withContext(Dispatchers.IO) {
            val httpsUrl = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon&current=temperature_2m,weather_code&hourly=temperature_2m,weather_code&forecast_days=2&timezone=auto"
            val httpUrl = httpsUrl.replaceFirst("https://", "http://")

            fun requestJson(targetUrl: String, timeoutMs: Int): String {
                val conn = (URL(targetUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "GET"
                    connectTimeout = timeoutMs
                    readTimeout = timeoutMs
                    useCaches = false
                    setRequestProperty("Connection", "close")
                    setRequestProperty("User-Agent", "LinzinDeskClock-Android")
                }
                try {
                    val code = conn.responseCode
                    if (code !in 200..299) throw java.io.IOException("HTTP error code: $code")
                    return conn.inputStream.bufferedReader().use { it.readText() }
                } finally {
                    conn.disconnect()
                }
            }

            try {
                val responseText = try {
                    requestJson(httpsUrl, timeoutMs = 6000)
                } catch (e: Exception) {
                    requestJson(httpUrl, timeoutMs = 8000)
                }

                val root = JSONObject(responseText)
                val currentObj = root.getJSONObject("current")
                val currentTemp = currentObj.getDouble("temperature_2m").toFloat()
                val currentCode = currentObj.getInt("weather_code")

                val hourlyObj = root.getJSONObject("hourly")
                val times = hourlyObj.getJSONArray("time")
                val temps = hourlyObj.getJSONArray("temperature_2m")
                val codes = hourlyObj.getJSONArray("weather_code")

                val nowCal = Calendar.getInstance()
                val currentHourInt = nowCal.get(Calendar.HOUR_OF_DAY)
                val hourlyResult = mutableListOf<HourlyWeather>()
                val inFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm", Locale.US)

                for (i in 0 until times.length()) {
                    val tStr = times.getString(i)
                    val date = inFormat.parse(tStr)
                    if (date != null) {
                        val cal = Calendar.getInstance().apply { time = date }
                        if (cal.get(Calendar.HOUR_OF_DAY) >= currentHourInt && cal.get(Calendar.DAY_OF_YEAR) == nowCal.get(Calendar.DAY_OF_YEAR)) {
                            hourlyResult.add(
                                HourlyWeather(
                                    hourOfDay = cal.get(Calendar.HOUR_OF_DAY),
                                    tempC = temps.getDouble(i).toFloat(),
                                    weatherCode = codes.getInt(i)
                                )
                            )
                            if (hourlyResult.size == 4) break
                        }
                    }
                }

                WeatherInfo(
                    cityName = cityName,
                    currentTempC = currentTemp,
                    currentWeatherCode = currentCode,
                    hourlyList = hourlyResult
                )
            } catch (e: Exception) {
                Log.e("WeatherRepository", "OpenMeteo fetch failed", e)
                null
            }
        }
}
