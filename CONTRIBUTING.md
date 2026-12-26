# Contribuir a TSuki

Prepara el entorno con los pasos de [Compilación](README.md#compilacion).

## Antes de enviar un cambio

```bash
./gradlew :app:compileFullDebugKotlin :app:compileFossDebugKotlin
./gradlew :app:testFullDebugUnitTest :app:testFossDebugUnitTest
```

El CI ejecuta estas mismas tareas. Indica siempre la variante: `:app:compileDebugKotlin` y `:app:testDebugUnitTest` son ambiguas y fallan.

## Notas técnicas

1. **`mocharealm:lyrics-ui` declara `minSdk 29`:** se mantiene compatibilidad con Android 7.0 (`minSdk 24`) mediante `<uses-sdk tools:overrideLibrary="com.mocharealm.accompanist.lyrics.ui" />` en `app/src/main/AndroidManifest.xml`.
2. **Ícono de notificación Media3:** `DefaultMediaNotificationProvider` no expone `setSmallIcon(...)`; el ícono se sobrescribe mediante el recurso `drawable/media3_notification_small_icon.xml`.
3. **Playlists paginadas de YouTube Music:** `TSukiInnerTubeClient.fetchPlaylistTracks` recorre todas las continuaciones (`postBrowseContinuation`) para soportar listas de más de 100 canciones.
4. **Sanitización de `dataSyncId`:** en peticiones `browse` y letras, `onBehalfOfUser` debe enviar solo el prefijo anterior a `||` para evitar respuestas `HTTP 500` en playlists públicas.
