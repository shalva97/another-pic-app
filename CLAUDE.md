# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

PicApp is an Android gallery app for viewing liked/saved media (images and videos) from external APIs. The current integration is with the X (Twitter) Liked Tweets API (`GET /2/users/:id/liked_tweets`). The architecture is designed to support multiple media source APIs in the future.

Core user flow:
1. App opens → OAuth 2.0 PKCE flow via Custom Tab if no token saved
2. After auth, liked posts with media load as a scrollable grid gallery
3. Tap a post → full-screen view
4. Tap left/right side of screen → navigate to previous/next media item
5. Dark mode toggle in the gallery top bar

## Build Commands

```bash
# Build debug APK
./gradlew assembleDebug

# Build release APK
./gradlew assembleRelease

# Run all unit tests
./gradlew test

# Run a single unit test class
./gradlew test --tests "com.example.picapp.ExampleUnitTest"

# Run instrumented tests (requires connected device/emulator)
./gradlew connectedAndroidTest

# Lint
./gradlew lint

# Clean build
./gradlew clean
```

## Tech Stack

- **Language:** Kotlin
- **UI:** Jetpack Compose + Material 3
- **Min SDK:** 28 (Android 9) / Target SDK: 37
- **Build:** AGP 9.4.1, Gradle 9.6.0, Kotlin 2.2.10
- **Compose BOM:** 2026.02.01
- **Networking:** Retrofit 2 + OkHttp 4 + Gson
- **Images:** Coil 2
- **Auth:** OAuth 2.0 PKCE via `androidx.browser` Custom Tabs + `EncryptedSharedPreferences`

All dependency versions are managed in `gradle/libs.versions.toml`.

## Architecture

```
com.example.picapp/
├── MainActivity.kt              # Holds TokenViewModel, handles onNewIntent OAuth callback
├── AppNavigation.kt             # NavHost: token → gallery → viewer
├── data/
│   ├── MediaSource.kt           # Interface: fetchMediaItems(): Result<List<MediaItem>>
│   ├── MediaItemCache.kt        # Singleton: shares item list between Gallery and Viewer VMs
│   ├── TokenRepository.kt       # EncryptedSharedPreferences: access + refresh tokens
│   ├── model/MediaItem.kt       # Domain model: PHOTO / VIDEO / ANIMATED_GIF, source enum
│   └── twitter/
│       ├── OAuthRepository.kt   # PKCE: buildAuthUrl(), exchangeCode(); CLIENT_ID is here
│       ├── TwitterApi.kt        # Retrofit interface: /2/users/me, /2/users/:id/liked_tweets
│       ├── TwitterModels.kt     # Gson DTOs for API responses
│       └── TwitterMediaSource.kt # Implements MediaSource; maps API response → MediaItem
└── ui/
    ├── token/                   # TokenScreen + TokenViewModel (activity-scoped via MainActivity)
    ├── gallery/                 # GalleryScreen + GalleryViewModel
    └── viewer/                  # ViewerScreen + ViewerViewModel (reads MediaItemCache)
```

### Key design decisions
- `TokenViewModel` is scoped to the `Activity` (via `by viewModels()`) and passed into `AppNavigation` explicitly — this is required so `onNewIntent` OAuth callbacks reach the same instance the screen observes.
- `MediaItemCache` is a singleton object that `GalleryViewModel` writes to after a successful fetch; `ViewerViewModel` reads from it. This avoids passing large lists through navigation arguments.
- Adding a new API source = implement `MediaSource`, add OAuth in its own repository, wire into the nav graph.

### X API notes
- Endpoint: `GET /2/users/:id/liked_tweets` (free tier, 75 req/15min per user)
- Auth: OAuth 2.0 User Context (PKCE), scopes: `tweet.read users.read like.read offline.access`
- Callback URI registered in X Developer Portal: `picapp://callback`
- The Bookmarks API (`/2/users/:id/bookmarks`) requires a paid plan ("credits depleted" = 402)
