package com.example.rainradar

import android.app.NotificationChannel
import android.app.NotificationChannelGroup
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.util.Calendar
import java.util.TimeZone

class RainNotificationWorker(appContext: Context, workerParams: WorkerParameters) :
    Worker(appContext, workerParams) {

    override fun doWork(): Result {
        // Nur zwischen 07:00 Uhr und 19:00 Uhr (Europe/Berlin) ausführen
        val calendar = Calendar.getInstance(TimeZone.getTimeZone("Europe/Berlin"))
        val currentHour = calendar.get(Calendar.HOUR_OF_DAY)
        if (currentHour < 7 || currentHour >= 19) {
            return Result.success()
        }

        createNotificationChannels()

        val sharedPrefs = applicationContext.getSharedPreferences("RainRadarPrefs", Context.MODE_PRIVATE)
        val lat = sharedPrefs.getFloat("last_lat", 48.8075f).toDouble()
        val lon = sharedPrefs.getFloat("last_lon", 11.3686f).toDouble()

        try {
            val currentUrl = "https://api.brightsky.dev/current_weather?lat=$lat&lon=$lon"
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                setRequestProperty("User-Agent", "RainRadarApp/1.0")
                connectTimeout = 8000
                readTimeout = 8000
            }
            val json = JSONObject(conn.inputStream.bufferedReader().use { it.readText() })
            val weather = json.getJSONObject("weather")
            val condition = weather.optString("condition", "dry")
            val precip10 = weather.optDouble("precipitation_10", 0.0)

            var eventMessage = ""
            var channelId = "channel_rain"

            if (precip10 > 0.05 || condition in setOf("rain", "snow", "sleet", "hail", "thunderstorm")) {
                eventMessage = when (condition) {
                    "snow", "sleet" -> "Aktuell Schneefall an deinem Standort"
                    "thunderstorm" -> "Aktuell Gewitter an deinem Standort"
                    "hail" -> "Aktuell Hagel an deinem Standort"
                    else -> "Es regnet derzeit an deinem Standort"
                }
                channelId = if (condition in setOf("thunderstorm", "hail")) "channel_storm" else "channel_rain"
            }

            // Amtliche DWD-Unwetterwarnungen prüfen
            try {
                val alertsUrl = "https://api.brightsky.dev/alerts?lat=$lat&lon=$lon"
                val alertsConn = (URL(alertsUrl).openConnection() as HttpURLConnection).apply {
                    setRequestProperty("User-Agent", "RainRadarApp/1.0")
                    connectTimeout = 5000
                    readTimeout = 5000
                }
                val alertsJson = JSONObject(alertsConn.inputStream.bufferedReader().use { it.readText() })
                val alertsArray = alertsJson.optJSONArray("alerts")
                if (alertsArray != null && alertsArray.length() > 0) {
                    val eventDe = alertsArray.getJSONObject(0).optString("event_de", "")
                    if (eventDe.isNotEmpty()) {
                        eventMessage = "DWD-Warnung: $eventDe"
                        channelId = "channel_storm"
                    }
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }

            if (eventMessage.isNotEmpty()) {
                val lastMsg = sharedPrefs.getString("last_notification_msg", "")
                val lastTime = sharedPrefs.getLong("last_notification_time", 0L)
                val currentTime = System.currentTimeMillis()

                if (lastMsg != eventMessage || (currentTime - lastTime) > 3 * 60 * 60 * 1000L) {
                    sharedPrefs.edit()
                        .putString("last_notification_msg", eventMessage)
                        .putLong("last_notification_time", currentTime)
                        .apply()

                    sendWeatherNotification(eventMessage, channelId)
                }
            }
        } catch (e: Exception) {
            e.printStackTrace()
            return Result.retry()
        }

        return Result.success()
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val notificationManager = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val groupId = "weather_warnings_group"
            notificationManager.createNotificationChannelGroup(NotificationChannelGroup(groupId, "Warnungen"))

            notificationManager.createNotificationChannel(
                NotificationChannel("channel_rain", "Regen- & Niederschlagswarnungen", NotificationManager.IMPORTANCE_HIGH).apply {
                    group = groupId
                }
            )
            notificationManager.createNotificationChannel(
                NotificationChannel("channel_storm", "Unwetter, Gewitter & DWD-Warnungen", NotificationManager.IMPORTANCE_HIGH).apply {
                    group = groupId
                }
            )
        }
    }

    private fun sendWeatherNotification(message: String, channelId: String) {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext, 0, intent,
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        val builder = NotificationCompat.Builder(applicationContext, channelId)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle("Regen Radar")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        with(NotificationManagerCompat.from(applicationContext)) {
            try {
                notify(2002, builder.build())
            } catch (e: SecurityException) {
                e.printStackTrace()
            }
        }
    }
}