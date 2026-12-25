# VISHIFY UG V3.1 source update

## Catalogue export and AI reimport fixes

- ChatGPT preparation now flags missing permanent `song_id` and `artist_id` values and instructs AI not to invent them.
- ChatGPT preparation now flags invalid/missing HTTPS audio URLs and requests source verification.
- Preparation now detects missing Artist record links and placeholder artist/song names.
- Artist names are resolved from the linked Artist record when the track's denormalized artist name is empty or a placeholder.
- Catalogue genre validation now uses the active Firebase genre catalogue supplied by the admin screen; the existing fallback genre list is used only when the catalogue is unavailable/empty.
- AI result reimport now rejects rows with missing `artist_id`, missing catalogue Artist IDs, or mismatched Artist IDs. A matching Song ID alone is not enough to apply changes.
- Added unit tests for missing permanent IDs, invalid audio URLs, Firebase genre validation, linked artist-name fallback, and strict Artist ID reimport validation.

## Important build configuration

This source archive intentionally does not contain `app/google-services.json`, debug signing keys, or release signing keys. Restore your own Firebase configuration and signing files before building. Never share or replace your private release keystore.

## Verification status

Source-level changes and call sites were reviewed. Automated Gradle tests could not be run in the packaging environment because Gradle 9.3.1 could not be downloaded (`UnknownHostException: services.gradle.org`). Run `./gradlew testDebugUnitTest` and `./gradlew assembleDebug` in your Termux environment with the Gradle distribution and Android SDK available before installing.
