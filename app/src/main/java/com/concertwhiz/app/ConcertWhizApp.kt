package com.concertwhiz.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.concertwhiz.app.core.notification.TourAlertManager
import com.concertwhiz.app.core.notification.TourNotificationHelper
import com.concertwhiz.app.domain.repository.SettingsRepository
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class ConcertWhizApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var tourNotificationHelper: TourNotificationHelper

    @Inject
    lateinit var tourAlertManager: TourAlertManager

    @Inject
    lateinit var settingsRepository: SettingsRepository

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()

    override fun onCreate() {
        super.onCreate()
        tourNotificationHelper.ensureChannel()
        appScope.launch {
            val enabled = settingsRepository.observeSettings().first().tourNotificationsEnabled
            tourAlertManager.syncSchedule(enabled)
        }
    }
}
