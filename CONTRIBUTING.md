# Contributing to TSuki

Set up your environment with the [Build](README.md#build) steps.

## Before submitting a change

```bash
./gradlew :app:compileFullDebugKotlin :app:compileFossDebugKotlin
./gradlew :app:testFullDebugUnitTest :app:testFossDebugUnitTest
```

CI runs these same tasks. Always name the variant: `:app:compileDebugKotlin` and `:app:testDebugUnitTest` are ambiguous and fail.

`README.md` and `README.es.md` have the same content. If you change one, update the other.

## Technical notes

1. **`mocharealm:lyrics-ui` declares `minSdk 29`:** Android 7.0 (`minSdk 24`) stays supported through `<uses-sdk tools:overrideLibrary="com.mocharealm.accompanist.lyrics.ui" />` in `app/src/main/AndroidManifest.xml`.
2. **Media3 notification icon:** `DefaultMediaNotificationProvider` does not expose `setSmallIcon(...)`; the icon is overridden with the `drawable/media3_notification_small_icon.xml` resource.
3. **Paginated YouTube Music playlists:** `TSukiInnerTubeClient.fetchPlaylistTracks` follows every continuation (`postBrowseContinuation`) to support lists of more than 100 songs.
4. **`dataSyncId` sanitization:** in `browse` and lyrics requests, `onBehalfOfUser` must send only the part before `||` to avoid `HTTP 500` responses on public playlists.
