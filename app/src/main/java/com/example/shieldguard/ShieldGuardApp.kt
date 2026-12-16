package com.example.shieldguard

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import com.example.shieldguard.di.AppContainer

class ShieldGuardApp : Application() {

    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ALERTS, "Security alerts", NotificationManager.IMPORTANCE_HIGH),
        )
    }

    companion object {
        const val CHANNEL_ALERTS = "security_alerts"
    }
}
