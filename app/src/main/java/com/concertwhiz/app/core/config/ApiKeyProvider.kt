package com.concertwhiz.app.core.config

import com.concertwhiz.app.BuildConfig
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ApiKeyProvider @Inject constructor() {
    val lastFmApiKey: String get() = BuildConfig.LASTFM_API_KEY
    val seatGeekClientId: String get() = BuildConfig.SEATGEEK_CLIENT_ID
    val seatGeekClientSecret: String get() = BuildConfig.SEATGEEK_CLIENT_SECRET
    val songkickApiKey: String get() = BuildConfig.SONGKICK_API_KEY
    val setlistFmApiKey: String get() = BuildConfig.SETLISTFM_API_KEY

    val hasLastFmKey: Boolean get() = lastFmApiKey.isNotBlank()
    val hasSeatGeekKey: Boolean get() = seatGeekClientId.isNotBlank()
    val hasSongkickKey: Boolean get() = songkickApiKey.isNotBlank()
    val hasSetlistFmKey: Boolean get() = setlistFmApiKey.isNotBlank()

    /** True if at least one live concert event API has credentials configured. */
    val hasAnyConcertProviderKey: Boolean
        get() = hasSeatGeekKey || hasSongkickKey
}
