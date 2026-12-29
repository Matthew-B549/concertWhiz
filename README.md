# Concert Whiz

An Android app (Kotlin + Jetpack Compose + Material 3, MVVM) that recommends and searches upcoming local concerts based on your music taste.

## Download

- **[Download Latest APK — v1.0.2 (Direct 1-Click Download)](https://github.com/Matthew-B549/concertWhiz/releases/latest/download/ConcertWhiz-v1.0.2.apk)** — install directly on Android (API 26+).
- **[All Releases & Release Notes](https://github.com/Matthew-B549/concertWhiz/releases/latest)** — browse GitHub Releases.
- **[Download Source Code (ZIP)](https://github.com/Matthew-B549/concertWhiz/archive/refs/heads/main.zip)** — download the full project directly from GitHub.
- **Clone via Git:**
  ```bash
  git clone https://github.com/Matthew-B549/concertWhiz.git
  ```

## Setup

1. Open this project in **Android Studio** (or build via CLI with Gradle 9.6 / JDK 17+).
2. Copy `local.properties.example` to `local.properties` and add your API keys:
   ```properties
   SEATGEEK_CLIENT_ID=your_seatgeek_client_id
   SEATGEEK_CLIENT_SECRET=your_seatgeek_client_secret
   SETLISTFM_API_KEY=your_setlistfm_key
   SONGKICK_API_KEY=
   ```
3. Run the app on an emulator or Android device (API 26+).
   - **No concert API key yet?** Concert Whiz automatically runs in **Demo / Mock Data** mode so you can test the full UI immediately.

## Architecture Highlights

- **Location & Radius (`Settings`)**: Manual city geocoding, quick city presets, or GPS via `FusedLocationProviderClient`, plus a 10–200 mile radius slider persisted in DataStore Preferences.
- **Privacy-First Taste Profile (`My Artists`)**: Room database storing followed, pinned, and similar artists with frequency-only play counts (no per-play timestamps or song logs). Supports manual add/pin/remove, **Now Playing notification frequency tracking** (YouTube Music, Spotify, Apple Music, etc.), and client-side **Google Takeout YouTube Music JSON** import.
- **Unified Multi-API Repository**: `ConcertRepository` fans out across all configured `ConcertEventProvider` adapters (bound via Hilt `@IntoSet` — SeatGeek and Songkick stub, plus Setlist.fm enrichment), deduplicates overlapping events by `(artist + venue + date)`, caches results in Room, and ranks by affinity (`Exact Favorite > Similar Artist > Genre Match > Discovery`).
