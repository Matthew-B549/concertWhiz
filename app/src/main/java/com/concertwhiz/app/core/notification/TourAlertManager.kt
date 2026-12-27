package com.concertwhiz.app.core.notification

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.concertwhiz.app.core.config.ApiKeyProvider
import com.concertwhiz.app.core.util.AppError
import com.concertwhiz.app.core.util.AppResult
import com.concertwhiz.app.data.local.db.NotifiedTourDao
import com.concertwhiz.app.data.local.db.NotifiedTourEntity
import com.concertwhiz.app.domain.repository.ArtistRepository
import com.concertwhiz.app.domain.repository.SettingsRepository
import com.concertwhiz.app.domain.usecase.CheckFavoriteArtistToursUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

sealed interface TourAlertCheckResult {
    data object Disabled : TourAlertCheckResult
    data object ApiNotConfigured : TourAlertCheckResult
    data object NotificationPermissionMissing : TourAlertCheckResult
    data object NoNewTours : TourAlertCheckResult
    data class Notified(val count: Int, val artistNames: List<String>) : TourAlertCheckResult
    data class Failed(val message: String, val retryable: Boolean) : TourAlertCheckResult
}

@Singleton
class TourAlertManager @Inject constructor(
    @ApplicationContext private val context: Context,
    private val settingsRepository: SettingsRepository,
    private val artistRepository: ArtistRepository,
    private val notifiedTourDao: NotifiedTourDao,
    private val apiKeyProvider: ApiKeyProvider,
    private val checkFavoriteArtistToursUseCase: CheckFavoriteArtistToursUseCase,
    private val tourNotificationHelper: TourNotificationHelper
) {
    companion object {
        private const val UNIQUE_WORK_NAME = "favorite_artist_tour_alerts"
        private const val CHECK_INTERVAL_HOURS = 12L
        private const val RETENTION_MS = 180L * 24 * 60 * 60 * 1000
    }

    fun syncSchedule(enabled: Boolean) {
        if (enabled) {
            schedulePeriodicCheck()
        } else {
            cancelPeriodicCheck()
        }
    }

    fun schedulePeriodicCheck() {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<TourAlertWorker>(
            CHECK_INTERVAL_HOURS,
            TimeUnit.HOURS
        )
            .setConstraints(constraints)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            UNIQUE_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun cancelPeriodicCheck() {
        WorkManager.getInstance(context).cancelUniqueWork(UNIQUE_WORK_NAME)
    }

    suspend fun checkAndNotify(ignoreDisabledFlag: Boolean = false): TourAlertCheckResult {
        val settings = settingsRepository.observeSettings().first()
        if (!ignoreDisabledFlag && !settings.tourNotificationsEnabled) {
            return TourAlertCheckResult.Disabled
        }
        if (!apiKeyProvider.hasAnyConcertProviderKey) {
            return TourAlertCheckResult.ApiNotConfigured
        }
        if (!tourNotificationHelper.canPostNotifications()) {
            return TourAlertCheckResult.NotificationPermissionMissing
        }

        val artists = artistRepository.observeAllArtists().first()
        val alreadyNotifiedIds = notifiedTourDao.getAllNotifiedEventIds().toSet()

        return when (
            val result = checkFavoriteArtistToursUseCase.checkForNewTours(
                settings = settings,
                artists = artists,
                alreadyNotifiedEventIds = alreadyNotifiedIds,
                forceRefresh = true
            )
        ) {
            is AppResult.Success -> {
                val newTours = result.data
                if (newTours.isEmpty()) {
                    TourAlertCheckResult.NoNewTours
                } else {
                    val posted = tourNotificationHelper.showTourAlerts(newTours)
                    if (posted > 0) {
                        val now = System.currentTimeMillis()
                        notifiedTourDao.insertAll(
                            newTours.map { event ->
                                NotifiedTourEntity(
                                    eventId = event.id,
                                    artistName = event.artistName,
                                    eventName = event.eventName,
                                    localDate = event.localDate,
                                    notifiedAtEpochMs = now
                                )
                            }
                        )
                        notifiedTourDao.deleteOlderThan(now - RETENTION_MS)
                        TourAlertCheckResult.Notified(
                            count = newTours.size,
                            artistNames = newTours.map { it.artistName }.distinct()
                        )
                    } else {
                        TourAlertCheckResult.NotificationPermissionMissing
                    }
                }
            }

            is AppResult.Error -> {
                val retryable = result.error is AppError.Network || result.error is AppError.RateLimited
                TourAlertCheckResult.Failed(result.error.userMessage, retryable = retryable)
            }
        }
    }
}
