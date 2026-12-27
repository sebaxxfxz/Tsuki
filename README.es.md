<div align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.webp" width="120" height="120" alt="TSuki" />

  <h1>TSuki</h1>

  <p><a href="README.md">English</a> · <b>Español</b></p>

  <p>
    <strong>Cliente nativo de música y video para Android construido en Kotlin y Jetpack Compose.</strong><br />
    <sub>Streaming sin anuncios, letras karaoke palabra por palabra, crossfade equal-power, multi-cuenta y Material 3 Expressive.</sub>
  </p>

  <p>
    <a href="https://sebaxxfxz.github.io/Tsuki/"><b>Web</b></a> ·
    <a href="#capturas"><b>Capturas</b></a> ·
    <a href="#descargar"><b>Descargar</b></a> ·
    <a href="#caracteristicas"><b>Características</b></a> ·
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
    <img src="https://img.shields.io/badge/Kotlin-2.2-7f52ff?style=flat-square&logo=kotlin&logoColor=white&labelColor=111318" alt="Kotlin 2.2" />
    <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285f4?style=flat-square&logo=jetpackcompose&logoColor=white&labelColor=111318" alt="Jetpack Compose Material 3" />
    <img src="https://img.shields.io/badge/Media3-ExoPlayer-f97316?style=flat-square&labelColor=111318" alt="Media3 ExoPlayer" />
  </p>
</div>

---

> [!IMPORTANT]
> **Disponibilidad y aviso de uso:** TSuki es un cliente independiente de código abierto que se conecta a YouTube y YouTube Music. Si YouTube Music no está disponible en tu región, necesitarás una VPN o proxy en una región compatible. El uso con tu cuenta corre bajo tu responsabilidad.

> [!TIP]
> **Fuente oficial:** Descarga TSuki únicamente desde [GitHub Releases](https://github.com/sebaxxfxz/TSuki/releases/latest) o mediante [Obtainium](https://apps.obtainium.imranr.dev/redirect?r=obtainium://add/https://github.com/sebaxxfxz/TSuki). No existe publicación oficial en Google Play.

---

<a id="capturas"></a>

## Capturas

<table>
  <tr>
    <td align="center" width="33%"><img src="docs/screenshots/reproductor.webp" width="250" alt="Reproductor con portada, barra de progreso y controles" /><br /><sub><b>Reproductor</b></sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/letras.webp" width="250" alt="Letras sincronizadas con la palabra actual resaltada" /><br /><sub><b>Letras karaoke</b></sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/cola.webp" width="250" alt="Cola de reproducción editable" /><br /><sub><b>Cola</b></sub></td>
  </tr>
  <tr>
    <td align="center" width="33%"><img src="docs/screenshots/biblioteca.webp" width="250" alt="Biblioteca con la pestaña de música local" /><br /><sub><b>Biblioteca</b></sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/sonido.webp" width="250" alt="Panel de sonido con velocidad, tono y ecualizador" /><br /><sub><b>Sonido</b></sub></td>
    <td align="center" width="33%"><img src="docs/screenshots/ajustes.webp" width="250" alt="Pantalla de configuración" /><br /><sub><b>Ajustes</b></sub></td>
  </tr>
</table>

<sub>Las canciones, los artistas y las portadas de las capturas son ficticios.</sub>

---

<a id="descargar"></a>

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

Requiere Android 7.0 o superior. Elige el APK según tu dispositivo:

| Archivo | Dispositivos |
| :--- | :--- |
| `TSuki-v<versión>-full-arm64-v8a.apk` | **Recomendado.** Casi todos los teléfonos actuales (64 bits). |
| `TSuki-v<versión>-full-armeabi-v7a.apk` | Teléfonos antiguos de 32 bits. |
| `TSuki-v<versión>-full-x86_64.apk` | Emuladores y dispositivos x86_64. |
| `TSuki-v<versión>-full-universal.apk` | Cualquiera de los anteriores. Pesa más; úsalo si no sabes cuál elegir. |

Los archivos `foss` (`TSuki-v<versión>-foss-*.apk`) son la variante sin Discord.

---

<a id="caracteristicas"></a>

## Características

### Reproducción
- **Sin anuncios:** streaming desde YouTube Music, con NewPipeExtractor como respaldo.
- **Crossfade y AutoMix:** mezcla equal-power o gapless. AutoMix analiza el ritmo y las voces en el propio dispositivo, con modelos que se descargan aparte.
- **Envío a dispositivos:** reproducción en Google Cast (solo `full`), DLNA y FCast.
- **Música y video:** video hasta 1080p, subtítulos, SponsorBlock y Return YouTube Dislike.
- **Cola editable y filtro de IA:** reordena con gestos, deja que la radio continúe al terminar y filtra música generada por IA en colas automáticas, recomendaciones y radios.
- **Descargas sin conexión e inteligentes:** gestor de descargas, descargas inteligentes diarias por Wi-Fi y playlists disponibles sin conexión.
- **Android Auto**, segundo plano y temporizador de apagado.

### Letras y descubrimiento
- **Karaoke palabra por palabra** con Enhanced LRC y TTML, además de traducción (Google, o Gemini con tu propia clave) y romanización.
- **Varias fuentes de letras**, entre ellas LRCLIB, BetterLyrics, KuGou y YouTube, además de un editor integrado.
- **Crea tu radio:** elige de 1 a 5 artistas o canciones, variedad y ambiente, y guárdala como playlist.
- **Reconocimiento de canciones** del entorno, desde cualquier app con burbuja flotante, e historial.
- **Suscripciones, Shorts y comentarios** de YouTube sin salir de la app.

### Sonido
- **Ecualizador y DSP:** perfiles, AutoEQ por dispositivo de salida, crossfeed, amplitud estéreo, reverberación, reducción de voz y audio 8D.
- **Salida Bit-Perfect** para DAC compatibles (Android 14 o superior), además de códec Bluetooth y detalles del stream.
- **Bass Boost, Virtualizer** y normalización de volumen.
- **Velocidad y tono** en tiempo real.

### Biblioteca y copias de seguridad
- **Varias cuentas de Google** con cambio rápido.
- **Playlists, Me gusta y música local** en un solo lugar.
- **Importación** desde Spotify (JSON, CSV, M3U) y respaldos ZIP de ArchiveTune.
- **Copia de seguridad selectiva y automática** en ZIP o JSON.

### Personalización
- **Material 3 Expressive** con tema claro, oscuro y OLED.
- **Reproductor configurable:** fondos animados, estilos, controles y portadas.
- **Modo AOD**, widgets de tocadiscos, estadísticas y reproductor expresivo, íconos alternativos y tarjetas de estadísticas para compartir.
- **Discord Rich Presence** opcional.

Consulta [CHANGELOG.md](CHANGELOG.md) para ver el historial completo de versiones.

---

<a id="arquitectura"></a>

## Arquitectura

Kotlin, Jetpack Compose, Media3, Ktor, Koin, Room y DataStore. Las versiones exactas están en [`libs.versions.toml`](gradle/libs.versions.toml).

| Módulo | Responsabilidad |
| :--- | :--- |
| `:app` | Interfaz Compose, servicio de reproducción, letras, cuentas, widgets e importadores. |
| `:core:domain` | Modelos de dominio. |
| `:core:data` | Persistencia local con Room. |
| `:core:network` | Cliente InnerTube, extractor de respaldo, SponsorBlock y Return YouTube Dislike. |
| `:core:playback` | Políticas de cola y audio, crossfade y planificación de AutoMix. |

---

<a id="compilacion"></a>

## Compilación

Necesitas **JDK 21**, el **Android SDK** (API 37) y un archivo `local.properties` en la raíz con `sdk.dir=/ruta/a/tu/Android/Sdk`.

```bash
git clone https://github.com/sebaxxfxz/TSuki.git
cd TSuki
./gradlew :app:assembleFullDebug
```

El APK queda en `app/build/outputs/apk/full/debug/`, por ejemplo `app-full-arm64-v8a-debug.apk`.

| Variante | Diferencia |
| :--- | :--- |
| `full` | Incluye Discord Rich Presence. |
| `foss` | Sin Discord. Se instala junto a `full` como `com.example.tsuki.foss`. Compílala con `:app:assembleFossDebug`. |

Para pruebas y notas técnicas, consulta [CONTRIBUTING.md](CONTRIBUTING.md) (en inglés).

---

<a id="creditos"></a>

## Créditos

| Proyecto | Aporte | Licencia |
| :--- | :--- | :--- |
| [NewPipe Extractor](https://github.com/TeamNewPipe/NewPipeExtractor) | Extracción de streams y respaldo de comentarios | GPL-3.0 |
| [Better Lyrics](https://github.com/better-lyrics/better-lyrics) | Mejora y sincronización de letras | GPL-3.0 |
| [LRCLIB](https://lrclib.net) | Base abierta de letras sincronizadas | MIT / Pública |
| [InnerTune](https://github.com/z-huang/InnerTune) | Referencia inicial de arquitectura e InnerTube | GPL-3.0 |
| [Flow](https://github.com/Flow-Tube/Flow) | Base de la integración con NewPipe Extractor y sus utilidades | GPL-3.0 |
| [Beat This!](https://github.com/CPJKU/beat_this) | Modelo de ritmo para AutoMix | MIT |
| [Open-Unmix](https://github.com/sigsep/open-unmix-pytorch) | Modelo de separación de voces para AutoMix | MIT |
| [ONNX Runtime](https://github.com/microsoft/onnxruntime) | Inferencia en el dispositivo | MIT |

Los avisos de AutoMix y Flow están en [NOTICE.md](NOTICE.md).

---

Distribuido bajo la [GNU General Public License v3.0](LICENSE).
