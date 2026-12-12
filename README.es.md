# Arcanía

[English](README.md) · **Español**

Reproductor de música **open source** para Android que se conecta a tu servidor [Navidrome](https://www.navidrome.org/)
(o cualquier servidor compatible con Subsonic / OpenSubsonic). También reproduce podcasts, radios por internet y
audio de YouTube, e incluye un juego musical por equipos con canciones de tu propia biblioteca.

## Capturas

<p align="center">
  <img src="docs/screenshots/home.jpg" alt="Inicio" width="250">
  <img src="docs/screenshots/podcasts.jpg" alt="Podcasts" width="250">
  <img src="docs/screenshots/quiz-snippet.jpg" alt="Juego musical: ronda de fragmento" width="250">
</p>
<p align="center">
  <img src="docs/screenshots/player-landscape.jpg" alt="Reproductor completo en horizontal" width="760">
</p>
<p align="center">
  <img src="docs/screenshots/quiz-timeline.jpg" alt="Juego musical: ronda de línea temporal" width="760">
</p>

## Funciones

### Inicio y biblioteca

- **Inicio**: mix de pistas, mix de álbumes, mix de favoritos, mix por década (selector de década) y por género;
  álbumes y canciones añadidos recientemente, últimos reproducidos, artistas aleatorios, más escuchados y "redescubre".
- **Biblioteca**: álbumes (con ordenación y scroll infinito), artistas (en lista o cuadrícula), todas las canciones,
  favoritos y géneros, con barra de desplazamiento rápido con índice y búsqueda deslizando hacia abajo en cada pestaña.
- **Filtro por bibliotecas**: elige una o varias bibliotecas (music folders) de Navidrome y todo se filtra.
- **Playlists** del servidor importadas a la BD local; crear playlists y añadir canciones. Al añadir avisa si alguna
  canción ya estaba (añadir igualmente o solo las nuevas); con 6 o más playlists el diálogo muestra un buscador y las
  3 modificadas más recientemente.
- **Búsqueda** de artistas, álbumes y canciones, local, instantánea e insensible a tildes ("cancion" encuentra "Canción").
- **Selección múltiple**: mantén pulsada una canción en cualquier lista para seleccionar varias y reproducirlas
  a continuación, añadirlas a la cola o a una playlist, descargarlas o incluirlas/excluirlas de los mix.
- Favoritos (estrella) en canciones y álbumes, scrobbling al servidor.

### Sincronización, sin conexión y descargas

- **Base de datos local (Room) sincronizada con el servidor**: al iniciar sesión, cada 6 h y bajo demanda.
  Es incremental: solo descarga la biblioteca entera si Navidrome ha escaneado desde la última vez (o una vez por
  semana); si no, solo actualiza favoritos y escuchas. Toda la navegación y la búsqueda se sirven desde la BD local.
- **Modo sin conexión** (manual o automático sin red): solo muestra y reproduce lo descargado. Favoritos y
  reproducciones hechos sin conexión se envían al servidor al recuperar la red.
- **Descargas** de canciones, álbumes y playlists (WorkManager, sobreviven al cierre de la app). Las playlists
  marcadas como *Disponible sin conexión* descargan solas las canciones nuevas en cada sincronización.
- **Servidor caído**: si Navidrome no responde (o una canción no carga en el tiempo configurado, 30 s por defecto)
  aparece un aviso con botón de reintentar; la reproducción se pausa y se reanuda sola cuando el servidor vuelve.

### Reproductor

- **Reproducción en segundo plano** con Media3 (notificación, pantalla de bloqueo, auriculares/Bluetooth, foco de
  audio), con opción de **empezar a sonar al conectar unos auriculares o un altavoz Bluetooth**.
- Play/pausa, siguiente, anterior, **aleatorio** y **repetición** (todo / una).
- **Aleatorio real**: reordena la cola (la actual primero) y al desactivarlo vuelve al orden previo, incluidos los
  cambios manuales.
- **Reproductor completo**: desliza la carátula para cambiar de canción; título, artista y álbum (con año) son
  enlaces; si hay varios artistas (OpenSubsonic `artists`) se elige en un panel. Mini reproductor con títulos en marquesina.
- **Cola**: ver lo que viene, reordenar arrastrando, deslizar a la derecha = *reproducir siguiente*, a la izquierda
  = quitar, saltar, vaciar.
- **Mix instantáneo** (menú de cada canción, selección múltiple y botón ✦ del reproductor): crea una cola con
  canciones parecidas por artista, estilo, año (±3) y similares del servidor, combinables en Ajustes.
- **Continuar reproducción**: al acabar la cola añade canciones similares (Last.fm vía Navidrome + artista, género
  y década), marcadas con ∞ en la cola. Se pueden **excluir canciones de los mix**.
- En álbumes, artistas y playlists, **mantén pulsado Play 1,5 s** para añadirlo todo a la cola.
- **Velocidad de reproducción** 0,5×–2,5×, recordada entre sesiones.
- **Temporizador de apagado** con tiempos predefinidos o minutos a medida; solo descuenta mientras suena y baja el
  volumen al final. Puede activarse solo al escuchar un podcast de noche y cerrar la app al terminar.
- **Caché configurable** (256 MB–4 GB) y **precarga** de las próximas N canciones; caché de carátulas en disco
  configurable (64–512 MB).

### Letras

- **Letras sincronizadas** (OpenSubsonic `getLyricsBySongId`) con auto-scroll y toque para saltar; respaldo a letras
  simples (`getLyrics`) / LRC. La pantalla no se apaga mientras se ven las letras.

### Podcasts

- Independientes del servidor: suscripciones y episodios se guardan en el dispositivo.
- Pestañas: resumen, nuevos, suscripciones, en curso y descargas.
- **Búsqueda online** en el directorio de podcasts (iTunes Search API), podcasts populares o alta por dirección RSS.
- Marcar como escuchado / no escuchado, umbral de escuchado, notas del episodio y progreso que se reanuda donde lo dejaste.
- Actualización en segundo plano con intervalo configurable, **descarga automática** de episodios nuevos, descargas
  solo por Wi-Fi y borrado de los episodios escuchados.

### Radios por internet

- Las emisoras de Navidrome y las tuyas (Biblioteca → Radio). Muestra la canción que suena (metadatos ICY), admite
  streams directos, listas .pls/.m3u y HLS. Los administradores crean, editan y borran emisoras en el servidor
  (en cola si no hay red); el resto de usuarios las guarda en el dispositivo.

### YouTube

- Busca en YouTube y reproduce **solo el audio**, incluso sin tu servidor (NewPipeExtractor).

### Juego musical

Juego por equipos con canciones de tu biblioteca, desde el botón del mando en Inicio. Ocupa toda la pantalla.

- **Modos de juego**: **por turnos** (cada canción es de un equipo, con rebote y robos opcionales), **todos a la vez**
  (puntúa quien lo diga primero) o **pulsadores** (un botón por equipo en pantalla; el equipo que falla queda fuera
  en esa canción). Hasta 4 equipos con nombre, emoji y color; modo **horizontal** para dejar el móvil en la mesa
  entre los equipos.
- **Tipos de ronda**:
  - **Fragmento**: unos segundos de la canción (intro, mitad, final o cualquier parte); cuanto antes se acierte, más
    puntos. Los segundos de música y de respuesta por dificultad (fácil, normal, difícil, experto) son ajustables.
  - **Cámara lenta**: la canción empieza muy lenta y se acelera; efecto *cinta* opcional (baja también el tono).
  - **Año**: cuatro opciones, la década como pista ("198X") o sin ayuda, con teclado numérico; puntos según cercanía.
  - **Letras**: versos con las palabras del título tapadas; cada verso extra resta puntos.
  - **Línea temporal**: cada equipo construye su propia línea colocando canciones en el tiempo, con temporizadores
    de escucha y respuesta, bonus por nombrar la canción y robos.
  - **Carátula**: la portada de un álbum en bloques grandes que se va nitidificando poco a poco.
- **Respuestas** en voz alta (un juez da los puntos), **escritas** (tolerantes con erratas, tildes y extras como
  "Remastered") o **por voz** (reconocedor sin conexión cuando tiene el idioma).
- **Plantillas predefinidas** (Rápida, Clásica, Línea temporal, Experto) y **rondas guardadas**; recuerda la última
  configuración.
- **Filtros de canciones**: bibliotecas, décadas, géneros, solo favoritas, solo etiquetadas con MusicBrainz y
  canciones conocidas primero.
- Confeti, podio, animaciones de puntos y vibración.

### Personalización y seguridad

- Temas: oscuro/claro/sistema, acento de la carátula, Material You, paletas predefinidas o color personalizado, y
  negro puro (OLED).
- **Idioma**: español, inglés o el del sistema.
- **Horizontal y pantallas anchas**: barra de navegación lateral y vistas divididas.
- **Credenciales cifradas** con una clave AES-256 del Android Keystore; la contraseña nunca se guarda.

## Requisitos

- Android 8.0 (API 26) o superior (`minSdk 26`, `targetSdk`/`compileSdk 37`).
- Un servidor Navidrome o Subsonic/OpenSubsonic para la biblioteca de música (podcasts, YouTube y las radios
  locales funcionan sin él).
- Para compilar: JDK 17+ y Android SDK 37.

## Compilar

```bash
./gradlew :app:assembleDebug
```

Si `JAVA_HOME` no está definido, usa el JBR que incluye Android Studio:

```bash
JAVA_HOME=/ruta/a/android-studio/jbr ./gradlew :app:assembleDebug
```

La versión debug se instala como `org.arcania.debug`, junto a la release. Tests unitarios:

```bash
JAVA_HOME=/ruta/a/android-studio/jbr ./gradlew :app:testDebugUnitTest
```

## Estructura del proyecto

```
app/src/main/java/org/arcania/
├── ArcaniaApp.kt     Application y contenedor de dependencias
├── data/             Repositorios, sincronización, descargas, ajustes, monitores de red/servidor
│   ├── api/          Cliente y modelos Subsonic / OpenSubsonic
│   ├── db/           Base de datos Room, entidades, migraciones y DAOs
│   ├── podcast/      Directorio, parser de feeds RSS, repositorio y trabajos en segundo plano
│   └── youtube/      Búsqueda en YouTube y streams de audio
├── playback/         PlaybackService de Media3, conexión con el reproductor, aleatorio, radio, temporizador
├── game/             Juego musical: configuración, motor, puntuación, comparación de respuestas, voz, efectos
└── ui/               Pantallas Compose: inicio, biblioteca, detalle, reproductor, podcasts, búsqueda,
                      ajustes, login, componentes y tema
```

## Tecnologías

Kotlin · Jetpack Compose (Material 3) · Media3 ExoPlayer + MediaSessionService (HLS, data source OkHttp) ·
OkHttp · kotlinx.serialization · Coroutines · Coil 3 · Room (KSP) · WorkManager · DataStore · Navigation Compose ·
Palette · NewPipeExtractor · Reorderable. La UI es 100 % Compose.

## Licencia

GPL-3.0 — ver [LICENSE](LICENSE).
