<div align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.webp" width="120" height="120" alt="TSuki" />

  <h1>TSuki</h1>

  <p>
    <strong>Cliente nativo de música y video para Android construido en Kotlin y Jetpack Compose.</strong><br />
    <sub>Streaming sin anuncios, letras karaoke palabra por palabra, crossfade equal-power, multi-cuenta y Material 3 Expressive.</sub>
  </p>

  <p>
    <a href="#descargar"><b>Descargar</b></a> ·
    <a href="#caracteristicas"><b>Características</b></a> ·
    <a href="#personalizacion"><b>Personalización</b></a> ·
    <a href="#arquitectura"><b>Arquitectura</b></a> ·
    <a href="#compilacion"><b>Compilación</b></a> ·
    <a href="#creditos"><b>Créditos</b></a>
  </p>

  <p>
    <a href="https://github.com/sebaxxfxz/TSuki/releases/latest">
      <img src="https://img.shields.io/github/v/release/sebaxxfxz/TSuki?style=for-the-badge&color=6366f1&labelColor=111318&logo=github" alt="Última versión" />
    </a>
    <a href="https://github.com/sebaxxfxz/TSuki/releases">
      <img src="https://img.shields.io/github/downloads/sebaxxfxz/TSuki/total?style=for-the-badge&color=0ea5e9&labelColor=111318" alt="Descargas" />
    </a>
    <a href="https://github.com/sebaxxfxz/TSuki/stargazers">
      <img src="https://img.shields.io/github/stars/sebaxxfxz/TSuki?style=for-the-badge&color=eab308&labelColor=111318" alt="Estrellas" />
    </a>
    <a href="https://github.com/sebaxxfxz/TSuki/issues">
      <img src="https://img.shields.io/github/issues/sebaxxfxz/TSuki?style=for-the-badge&color=ef4444&labelColor=111318" alt="Issues" />
    </a>
    <a href="LICENSE">
      <img src="https://img.shields.io/github/license/sebaxxfxz/TSuki?style=for-the-badge&color=22c55e&labelColor=111318" alt="Licencia GPL-3.0" />
    </a>
  </p>

  <p>
    <img src="https://img.shields.io/badge/Android-7.0%2B%20(API%2024)-3ddc84?style=flat-square&logo=android&logoColor=white&labelColor=111318" alt="Android 7.0+" />
    <img src="https://img.shields.io/badge/Kotlin-2.2.10-7f52ff?style=flat-square&logo=kotlin&logoColor=white&labelColor=111318" alt="Kotlin 2.2.10" />
    <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285f4?style=flat-square&logo=jetpackcompose&logoColor=white&labelColor=111318" alt="Jetpack Compose Material 3" />
    <img src="https://img.shields.io/badge/Media3-ExoPlayer%201.5.1-f97316?style=flat-square&labelColor=111318" alt="Media3 ExoPlayer" />
  </p>
</div>

---

> [!IMPORTANT]
> **Disponibilidad y aviso de uso:** TSuki es un cliente independiente de código abierto que se conecta a YouTube y YouTube Music. Si YouTube Music no está disponible en tu región, necesitarás una VPN o proxy en una región compatible. El uso con tu cuenta corre bajo tu responsabilidad.

> [!TIP]
> **Fuente oficial:** Descarga TSuki únicamente desde [GitHub Releases](https://github.com/sebaxxfxz/TSuki/releases/latest) o mediante [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/sebaxxfxz/TSuki). No existe publicación oficial en Google Play.

---

## Descargar

<div align="center">
  <p>
    <a href="https://github.com/sebaxxfxz/TSuki/releases/latest">
      <img src="https://img.shields.io/badge/Descargar%20APK-GitHub%20Releases-6366f1?style=for-the-badge&logo=github&logoColor=white&labelColor=111318" alt="Descargar APK desde GitHub Releases" />
    </a>
    <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/sebaxxfxz/TSuki">
      <img src="https://img.shields.io/badge/Seguir%20en-Obtainium-8b5cf6?style=for-the-badge&logo=android&logoColor=white&labelColor=111318" alt="Añadir a Obtainium" />
    </a>
  </p>
</div>

TSuki genera APKs divididos por arquitectura para mantener el instalador liviano. Elige el que corresponde a tu dispositivo:

| Archivo APK | Dispositivos compatibles |
| :--- | :--- |
| `app-arm64-v8a-release.apk` | **Recomendado.** La gran mayoría de teléfonos Android modernos (64 bits). |
| `app-armeabi-v7a-release.apk` | Teléfonos antiguos de 32 bits. |
| `app-x86_64-release.apk` | Emuladores Android y dispositivos x86_64. |

---

## Características

<table>
  <tr>
    <td width="50%" valign="top">
      <h3>Reproducción y Video</h3>
      <ul>
        <li><b>Sin anuncios:</b> streaming continuo vía InnerTube (YouTube Music) con respaldo automático en NewPipeExtractor.</li>
        <li><b>Crossfade real y AutoMix:</b> mezcla equal-power con doble motor ExoPlayer y opción gapless.</li>
        <li><b>Audio y video integrados:</b> alterna a video hasta 1080p con selector de calidad, pistas de audio, subtítulos, <b>SponsorBlock</b> y <b>Return YouTube Dislike</b>.</li>
        <li><b>Cola editable e infinita:</b> reordena con gestos y deja que la radio automática continúe al terminar.</li>
        <li><b>Segundo plano y deep-links:</b> reproducción con pantalla apagada, temporizador de apagado y apertura directa de enlaces de YouTube con radio.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>Letras y Descubrimiento</h3>
      <ul>
        <li><b>Karaoke palabra por palabra:</b> soporte Enhanced LRC y TTML con resaltado dinámico y autoscroll con corrección de deriva.</li>
        <li><b>Multi-proveedor resiliente:</b> más de 15 fuentes de letras (LRCLIB, BetterLyrics, KuGou, YouTube, YouLyPlus y más).</li>
        <li><b>Editor de letras:</b> edita y ajusta letras directamente desde el reproductor.</li>
        <li><b>Reconocimiento acústico:</b> identifica canciones del entorno mediante huella de audio estilo Shazam e historial guardado.</li>
        <li><b>Song DNA y comentarios:</b> consulta contexto de la pista y lee o publica comentarios de YouTube.</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>Motor de Audio y Control</h3>
      <ul>
        <li><b>Ecualizador gráfico:</b> bandas personalizables y perfiles persistentes por sesión.</li>
        <li><b>Efectos integrados:</b> Bass Boost, Virtualizer y ganancia de salida.</li>
        <li><b>Velocidad y pitch:</b> ajuste fino de tempo y tono en tiempo real.</li>
        <li><b>Salida de audio:</b> selector rápido de altavoz, auriculares o dispositivo Bluetooth desde el reproductor.</li>
        <li><b>Ahorro de datos:</b> política de calidad adaptable para reducir consumo móvil.</li>
      </ul>
    </td>
    <td width="50%" valign="top">
      <h3>Biblioteca, Multi-cuenta y Backups</h3>
      <ul>
        <li><b>Multi-cuenta de Google / YouTube:</b> guarda varias cuentas y cambia al instante con recarga automática del feed.</li>
        <li><b>Playlists y Me Gusta:</b> lectura paginada de listas largas, playlists de comunidad y creación de listas en YouTube Music.</li>
        <li><b>Descargas offline:</b> guarda audio o video para escuchar sin conexión.</li>
        <li><b>Importación flexible:</b> importa listas desde Spotify (JSON, CSV, M3U) y respaldos ZIP de ArchiveTune con emparejamiento difuso.</li>
        <li><b>Backup universal ZIP/JSON:</b> exporta e importa selectivamente playlists, favoritos, historial, letras, tags, suscripciones y ajustes.</li>
      </ul>
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <h3>Social y Estadísticas</h3>
      <ul>
        <li><b>Discord Rich Presence:</b> muestra lo que escuchas en Discord con inicio de sesión web o token y estado configurable.</li>
        <li><b>Estadísticas de escucha:</b> resúmenes por periodo, historial, perfil musical y tarjetas listas para compartir.</li>
        <li><b>Feed de suscripciones y Shorts:</b> sigue canales y explora novedades sin salir de la app.</li>
        <li><b>Playlists de la comunidad:</b> explora y reproduce listas curadas directamente desde el inicio de música.</li>
      </ul>
    </td>
    <td width="50%" valign="top" id="personalizacion">
      <h3>Personalización Material 3 Expressive</h3>
      <ul>
        <li><b>Fondos dinámicos del reproductor:</b> Mesh AGSL animado, Blur de carátula, Gradiente adaptativo o AMOLED puro, independientes del tema general.</li>
        <li><b>Estilos de reproductor y Canvas:</b> diseños Modern, Full Art y Classic, controles configurables, seekbar wavy y portadas animadas.</li>
        <li><b>Modo Always-On Display (AOD):</b> pantalla minimalista con reloj, letras y bloqueo por deslizamiento.</li>
        <li><b>Interfaz cohesiva:</b> barra de navegación flotante, hojas modales M3 unificadas, tema claro/oscuro/OLED puro, selector de ícono de la app y widgets Glance.</li>
      </ul>
    </td>
  </tr>
</table>

---

## Arquitectura y Desarrollo

<details id="arquitectura">
<summary><b>Estructura del proyecto</b></summary>
<br />

El código principal reside en `app/src/main/java/com/example/tsuki/` con separación por responsabilidad:

| Paquete | Responsabilidad |
| :--- | :--- |
| `ui/` | Pantallas Compose (`MusicScreen`, `HomeScreen`, `LibraryScreen`, `SettingsScreen`, `StatsScreen`), reproductor `MusicPlayerScreenV9`, hojas modales M3, temas y widgets Glance. |
| `playback/` | `PlayerController`, servicio Media3, motor de crossfade equal-power, AutoMix, cola persistente y procesadores de audio. |
| `lyrics/` | Proveedores multi-fuente, sanitización, caché y parsers Enhanced LRC / TTML. |
| `network/` | Cliente `TSukiInnerTubeClient` (Ktor), extractor NewPipe de respaldo, SponsorBlock y Return YouTube Dislike. |
| `auth/` | `YouTubeAuthManager` y selector multi-cuenta con persistencia independiente por perfil. |
| `data/` | Repositorios locales, historial, favoritos, descargas, backups ZIP/JSON y preferencias DataStore / SQLite raw (sin Room). |
| `domain/` | Modelos de dominio inmutables (`MediaTrack`, `LyricsEntry`). |
| `shazam/` | Generación de firmas acústicas y reconocimiento de canciones. |
| `spotify/` y `playlistimport/` | Parsers de exportación (JSON, CSV, M3U, ArchiveTune ZIP) y emparejamiento difuso. |
| `appicon/` | Cambio dinámico de ícono de lanzador mediante aliases de actividad. |

</details>

<details>
<summary><b>Stack técnico</b></summary>
<br />

| Componente | Tecnología / Versión |
| :--- | :--- |
| Lenguaje | Kotlin `2.2.10` (JVM 17) |
| Android Gradle Plugin | `9.3.1` (`minSdk 24` / `targetSdk 35` / `compileSdk 36`) |
| UI | Jetpack Compose BOM `2026.06.01` · Material 3 Expressive · Glance |
| Reproducción | AndroidX Media3 / ExoPlayer `1.5.1` |
| Red y extracción | Ktor `3.1.0` · OkHttp · NewPipeExtractor (fallback) |
| Imágenes | Coil `3.1.0` |
| Persistencia | DataStore `1.1.1` + SQLite raw (sin Room, DI manual sin Hilt) |
| Rendimiento | Baseline Profile (`app/src/main/baseline-prof.txt`) · R8 minify & resource shrinking en release |

</details>

<details id="compilacion">
<summary><b>Compilación desde código fuente</b></summary>
<br />

### Requisitos
- **JDK 21** (recomendado para compatibilidad con AGP 9 y Kotlin 2.2)
- **Android SDK** (API 36)
- Archivo `local.properties` en la raíz con `sdk.dir=/ruta/a/tu/Android/Sdk`

### Pasos

```bash
git clone https://github.com/sebaxxfxz/TSuki.git
cd TSuki

# Verificación rápida de Kotlin sin empaquetar APK
./gradlew :app:compileDebugKotlin

# Generar APKs de depuración por arquitectura
./gradlew :app:assembleDebug

# Ejecutar pruebas unitarias
./gradlew :app:testDebugUnitTest
```

Los APKs generados quedan en `app/build/outputs/apk/debug/` (por ejemplo `app-arm64-v8a-debug.apk`).

</details>

<details>
<summary><b>Notas técnicas para mantenedores</b></summary>
<br />

1. **`mocharealm:lyrics-ui` declara `minSdk 29`:** se mantiene compatibilidad con Android 7.0 (`minSdk 24`) mediante `<uses-sdk tools:overrideLibrary="com.mocharealm.accompanist.lyrics.ui" />` en `app/src/main/AndroidManifest.xml`.
2. **Ícono de notificación Media3 1.5.1:** `DefaultMediaNotificationProvider` no expone `setSmallIcon(...)`; el ícono se sobrescribe mediante el recurso `drawable/media3_notification_small_icon.xml`.
3. **Playlists paginadas de YouTube Music:** `TSukiInnerTubeClient.fetchPlaylistTracks` recorre todas las continuaciones (`postBrowseContinuation`) para soportar listas de más de 100 canciones.
4. **Sanitización de `dataSyncId`:** en peticiones `browse` y letras, `onBehalfOfUser` debe enviar solo el prefijo anterior a `||` para evitar respuestas `HTTP 500` en playlists públicas.

</details>

---

## Créditos

TSuki se apoya en proyectos de código abierto de la comunidad:

| Proyecto | Aporte / Referencia | Licencia |
| :--- | :--- | :--- |
| [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) | Extracción de streams y respaldo de comentarios de YouTube | GPL-3.0 |
| [Better Lyrics](https://github.com/better-lyrics/better-lyrics) | Mejora y sincronización de letras | GPL-3.0 |
| [LRCLIB](https://lrclib.net) | Base abierta de letras sincronizadas | MIT / Pública |
| [InnerTune](https://github.com/z-huang/InnerTune) | Referencia inicial de arquitectura e InnerTube | GPL-3.0 |

---

## Estadísticas

<div align="center">
  <a href="https://star-history.com/#sebaxxfxz/TSuki&Date">
    <img src="https://api.star-history.com/svg?repos=sebaxxfxz/TSuki&type=Date" alt="Star History de TSuki" width="680" />
  </a>
</div>

---

<div align="center">
  <p>Distribuido bajo licencia <a href="LICENSE"><b>GNU General Public License v3.0 (GPL-3.0)</b></a>.</p>
</div>
