package com.concertwhiz.app.data.repository

import com.concertwhiz.app.core.config.ApiKeyProvider
import com.concertwhiz.app.core.util.AppError
import com.concertwhiz.app.core.util.AppResult
import com.concertwhiz.app.core.util.EventDeduplicator
import com.concertwhiz.app.data.local.db.CachedConcertDao
import com.concertwhiz.app.data.local.db.CachedConcertEntity
import com.concertwhiz.app.data.remote.mock.MockConcertProvider
import com.concertwhiz.app.data.remote.provider.ConcertEventProvider
import com.concertwhiz.app.data.remote.setlistfm.SetlistFmProvider
import com.concertwhiz.app.domain.model.ArtistProfile
import com.concertwhiz.app.domain.model.ConcertEvent
import com.concertwhiz.app.domain.model.LocationSettings
import com.concertwhiz.app.domain.model.SetlistSummary
import com.concertwhiz.app.domain.repository.ConcertRepository
import com.concertwhiz.app.domain.usecase.RankConcertsUseCase
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class UnifiedConcertRepositoryImpl @Inject constructor(
    private val providers: Set<@JvmSuppressWildcards ConcertEventProvider>,
    private val setlistFmProvider: SetlistFmProvider,
    private val mockConcertProvider: MockConcertProvider,
    private val cachedConcertDao: CachedConcertDao,
    private val apiKeyProvider: ApiKeyProvider,
    private val deduplicator: EventDeduplicator,
    private val rankConcertsUseCase: RankConcertsUseCase
) : ConcertRepository {

    companion object {
        private const val CACHE_TTL_MS = 15 * 60 * 1000L // 15 minutes
    }

    override suspend fun getRecommendedConcerts(
        location: LocationSettings,
        artists: List<ArtistProfile>,
        forceRefresh: Boolean
    ): AppResult<List<ConcertEvent>> {
        if (location.useMockData || !apiKeyProvider.hasAnyConcertProviderKey) {
            val mock = mockConcertProvider.getMockEvents(location)
            val deduped = deduplicator.deduplicate(mock)
            return AppResult.Success(rankConcertsUseCase(deduped, artists))
        }

        val cacheKey = "rec_${location.cityName}_${location.radiusMiles}"
        if (!forceRefresh) {
            val cached = cachedConcertDao.getByCacheKey(cacheKey)
            val now = System.currentTimeMillis()
            if (cached.isNotEmpty() && (now - cached.first().cachedAtEpochMs) < CACHE_TTL_MS) {
                val ranked = rankConcertsUseCase(cached.map { it.toDomain() }, artists)
                return AppResult.Success(ranked)
            }
        }

        val liveResult = fetchFromConfiguredProviders(location, keyword = null, genre = null)
        return when (liveResult) {
            is AppResult.Success -> {
                val merged = deduplicator.deduplicate(liveResult.data)
                    .filter { (it.distanceMiles ?: 0.0) <= location.radiusMiles }

                val now = System.currentTimeMillis()
                cachedConcertDao.deleteByCacheKey(cacheKey)
                cachedConcertDao.insertAll(merged.map { CachedConcertEntity.fromDomain(it, cacheKey, now) })

                val ranked = rankConcertsUseCase(merged, artists)
                AppResult.Success(ranked, warnings = liveResult.warnings)
            }

            is AppResult.Error -> {
                // Gracefully fall back to Room cache if live providers failed or were rate-limited
                val fallbackCached = cachedConcertDao.getByCacheKey(cacheKey)
                if (fallbackCached.isNotEmpty()) {
                    val ranked = rankConcertsUseCase(fallbackCached.map { it.toDomain() }, artists)
                    AppResult.Success(
                        data = ranked,
                        warnings = listOf("${liveResult.error.userMessage} Showing cached results.")
                    )
                } else {
                    liveResult
                }
            }
        }
    }

    override suspend fun searchConcerts(
        query: String,
        genre: String?,
        location: LocationSettings,
        artists: List<ArtistProfile>
    ): AppResult<List<ConcertEvent>> {
        if (location.useMockData || !apiKeyProvider.hasAnyConcertProviderKey) {
            val mock = mockConcertProvider.getMockEvents(location, query = query, genreFilter = genre)
            val deduped = deduplicator.deduplicate(mock)
            return AppResult.Success(rankConcertsUseCase(deduped, artists))
        }

        return when (val liveResult = fetchFromConfiguredProviders(location, keyword = query, genre = genre)) {
            is AppResult.Success -> {
                val deduped = deduplicator.deduplicate(liveResult.data)
                    .filter { (it.distanceMiles ?: 0.0) <= location.radiusMiles }
                AppResult.Success(rankConcertsUseCase(deduped, artists), warnings = liveResult.warnings)
            }
            is AppResult.Error -> liveResult
        }
    }

    override suspend fun getArtistPastSetlists(artistName: String): AppResult<List<SetlistSummary>> =
        setlistFmProvider.getPastSetlists(artistName)

    private suspend fun fetchFromConfiguredProviders(
        location: LocationSettings,
        keyword: String?,
        genre: String?
    ): AppResult<List<ConcertEvent>> {
        val activeProviders = providers.filter { it.isConfigured }
        if (activeProviders.isEmpty()) {
            return AppResult.Error(AppError.MissingApiKey("Concert API"))
        }

        val results = coroutineScope {
            activeProviders.map { provider ->
                async { provider.source to provider.fetchEvents(location, keyword, genre) }
            }.awaitAll()
        }

        val combinedEvents = mutableListOf<ConcertEvent>()
        val warnings = mutableListOf<String>()
        var firstError: AppError? = null

        for ((_, result) in results) {
            when (result) {
                is AppResult.Success -> {
                    combinedEvents.addAll(result.data)
                    warnings.addAll(result.warnings)
                }
                is AppResult.Error -> {
                    if (firstError == null) firstError = result.error
                    warnings.add(result.error.userMessage)
                }
            }
        }

        return if (combinedEvents.isNotEmpty() || firstError == null) {
            AppResult.Success(combinedEvents, warnings = warnings.distinct())
        } else {
            AppResult.Error(firstError)
        }
    }
}
