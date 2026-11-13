# Sinfonier

Reproductor de música **open source** para Android que se conecta a tu servidor
[Navidrome](https://www.navidrome.org/) (o cualquier servidor compatible con Subsonic / OpenSubsonic).

## Funciones

- **Inicio**: añadidos recientemente, escuchados recientemente, más escuchados, favoritos, descubre y mezclas rápidas.
- **Biblioteca**: álbumes (con ordenación y scroll infinito), artistas, todas las canciones y favoritos.
- **Filtro por bibliotecas**: elige una o varias bibliotecas (music folders) de Navidrome y todo se filtra.
- **Playlists** del servidor, crear playlists y añadir canciones.
- **Búsqueda** de artistas, álbumes y canciones.
- **Reproducción en segundo plano** con Media3 (notificación, pantalla de bloqueo, auriculares/Bluetooth, foco de audio).
- Play/pausa, siguiente, anterior, **aleatorio** y **repetición** (todo / una).
- **Cola**: ver lo que viene, reordenar arrastrando, quitar, saltar, vaciar; *reproducir siguiente* y *añadir a la cola*
  (respetando el orden aleatorio).
- **Letras** sincronizadas (OpenSubsonic `getLyricsBySongId`) con auto-scroll y toque para saltar; respaldo a letras simples / LRC.
- Favoritos (estrella) en canciones y álbumes, scrobbling al servidor.
- Caché de audio (1 GB) y la cola se restaura al volver a abrir la app.
- Tema oscuro/claro y **color dinámico** extraído de la carátula actual.

## Stack

Kotlin · Jetpack Compose (Material 3) · Media3 ExoPlayer + MediaSessionService · OkHttp ·
kotlinx.serialization · Coil 3 · DataStore · Navigation Compose.

## Compilar

```bash
./gradlew :app:assembleDebug
```

Requiere JDK 17+ y Android SDK 37.

## Licencia

GPL-3.0
