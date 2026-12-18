# Luma Player

**Tu música. Tus vídeos. Tu mundo.** — Reproductor multimedia nativo para Android con estética **Liquid Glass** perteneciente al ecosistema **XanderAI**, 100% local-first con soporte para YouTube e IA integrado, en español (con soporte i18n preparado) y sin publicidad ni suscripciones.

## Funcionalidades principales

- **Diseño Liquid Glass personalizable**: Superficies translúcidas con desenfoque real, brillos especulares, iluminación ambiental dinámica extraída de las portadas, modo Claro/Oscuro/Automático, 7 colores de acento y personalización completa del fondo desde la galería del dispositivo (con persistencia, desenfoque, brillo, oscurecimiento, opacidad de tarjetas y restauración predeterminada).
- **Biblioteca multimedia local**: Escaneo automático y manual vía `MediaStore` + `ContentObserver`, extracción y caché local de portadas incrustadas ID3 (`APIC` / `MediaMetadataRetriever` / `loadThumbnail`), edición local de metadatos y carátulas personalizadas, filtros por duración, orden ascendente/descendente, detección de duplicados y exclusión de carpetas.
- **Reproductor avanzado**: Servicio en segundo plano con `Media3` / `ExoPlayer`, controles en pantalla de bloqueo y botones multimedia Bluetooth, reproducción **gapless**, **crossfade** configurable (0–12 s), gestos de deslizamiento para cambiar de pista, letras sincronizadas (`.lrc` e ID3 `USLT`), cola reorganizable y temporizador de apagado.
- **Audio y visualizadores en tiempo real**: Analizador PCM (`TeeAudioProcessor` + FFT Cooley-Tukey) con 4 modos reactivos (Espectro, Barras, Ondas, Circular) y ecualizador nativo de hardware de 10 bandas con refuerzo de graves y efecto 3D.
- **Playlists y reproductor de vídeo**: Creación, edición, reordenamiento, exportación/importación `.json` y `.m3u`, y visor de vídeo con pantalla completa, orientación y modo «Solo audio».

## Estructura del proyecto Android (`/android`)

- `android/app/src/main/java/com/xanderai/lumaplayer/`
  - `data/model/MediaModels.kt` — Modelos de pistas, vídeos, álbumes, artistas, playlists, filtros, duplicados, cola y ecualizador.
  - `data/local/LumaDatabase.kt` — Base de datos local **Room** (`v2`: playlists, favoritos, historial, cola guardada, rutas excluidas y ediciones de metadatos).
  - `data/preferences/LumaPreferences.kt` — Preferencias persistentes con **DataStore** (tema, fondo personalizado, transparencia, crossfade, gapless y sesión).
  - `data/repository/ArtworkCacheManager.kt` — Extracción binaria ID3v2 `APIC`, caché local de portadas, copias persistentes de fondos y paleta ambiental.
  - `data/repository/MediaStoreScanner.kt` & `LumaRepository.kt` — Escaneo incremental, filtros de exclusión, duplicados y exportación/importación JSON/M3U.
  - `playback/` — `AudioSpectrumProcessor.kt`, `EqualizerManager.kt`, `LumaMediaService.kt` y `PlaybackController.kt`.
  - `widget/LumaWidgetProvider.kt` — Widget nativo para pantalla de inicio.
  - `ui/` — Interfaz **Jetpack Compose** (`LumaTheme`, `GlassComponents`, pantallas en español y `LumaNavHost`) + recursos `res/values/` (ES) y `res/values-en/` (EN).

## Compilación de APK en GitHub Actions (Linux)

El flujo `.github/workflows/build-apk.yml` compila el proyecto Android en `ubuntu-latest` usando JDK 17, Android SDK y Gradle `8.10.2`, ejecutando `gradle assembleDebug` y `gradle assembleRelease` y publicando `LumaPlayer-debug-apk` (`app-debug.apk`) y `LumaPlayer-release-unsigned-apk` como artefactos descargables.
