# Arcanía

Reproductor de música **open source** para Android que se conecta a tu servidor
[Navidrome](https://www.navidrome.org/) (o cualquier servidor compatible con Subsonic / OpenSubsonic).

## Funciones

- **Inicio** estilo Symfonium: mix de pistas, mix de álbumes, mix de favoritos, mix por década (selector de década) y por género;
  álbumes y canciones añadidos recientemente, últimos reproducidos, artistas aleatorios, más escuchados y "redescubre".
- **Base de datos local (Room) sincronizada con el servidor**: al iniciar sesión, cada 6 h y bajo demanda.
  Es incremental: solo descarga la biblioteca entera si Navidrome ha escaneado desde la última vez (o una vez por
  semana); si no, solo actualiza favoritos y escuchas. Los cambios se aplican de golpe al terminar.
  Toda la navegación y la búsqueda se sirven desde la BD local: instantáneo y con muchas menos peticiones.
- **Modo sin conexión** (manual o automático sin red): solo muestra y reproduce lo descargado.
  Favoritos y reproducciones hechos sin conexión se envían al servidor al recuperar la red.
- **Descargas** de canciones, álbumes y playlists (WorkManager, sobreviven al cierre de la app).
  Las playlists marcadas como *Disponible sin conexión* descargan solas las canciones nuevas en cada sincronización.
- **Mix instantáneo** (menú de cada canción y botón ✦ del reproductor): crea una cola con canciones parecidas por
  artista, estilo, año (±3) y similares del servidor, combinables en Ajustes; las que cumplen más criterios salen
  más. Si la canción ya suena sigue sonando y se reemplaza el resto de la cola; si no, empieza a sonar.
- **Continuar reproducción**: al acabar la cola añade canciones similares (Last.fm vía Navidrome + artista, género y década); en la cola
  se marcan con ∞ delante del artista.
- **Biblioteca**: álbumes (con ordenación y scroll infinito), artistas, todas las canciones y favoritos.
- **Filtro por bibliotecas**: elige una o varias bibliotecas (music folders) de Navidrome y todo se filtra.
- **Playlists** del servidor importadas a la BD local; crear playlists y añadir canciones.
- **Búsqueda** de artistas, álbumes y canciones.
- **Reproducción en segundo plano** con Media3 (notificación, pantalla de bloqueo, auriculares/Bluetooth, foco de audio).
- Play/pausa, siguiente, anterior, **aleatorio** y **repetición** (todo / una).
- **Reproductor**: desliza la carátula para cambiar de canción (la siguiente/anterior entra mientras sale la actual).
  Título, artista y álbum (con año) centrados; toca el artista o el álbum para abrirlos; si hay varios artistas
  (OpenSubsonic `artists`) se elige en un panel. En el mini reproductor el swipe mueve el texto y la carátula
  cambia con un fundido.
- **Selección múltiple**: mantén pulsada una canción en cualquier lista para seleccionar varias y reproducirlas
  a continuación, añadirlas a la cola o a una playlist, descargarlas o incluirlas/excluirlas de los mix.
- Al añadir a una playlist avisa si alguna canción ya estaba (añadir igualmente o solo las nuevas). Con 6 o más
  playlists el diálogo muestra un buscador y las 3 modificadas más recientemente.
- **Barra inferior**: las pantallas interiores mantienen marcada su pestaña; pulsarla otra vez vuelve a su inicio.
- **Servidor caído**: si Navidrome no responde (o una canción no carga en el tiempo configurado, 30 s por defecto)
  aparece un aviso con botón de reintentar; la reproducción se pausa y se reanuda sola cuando el servidor vuelve.
- En álbumes, artistas y playlists, **mantén pulsado Play 1,5 s** para añadirlo todo a la cola (el botón se va rellenando).
- **Cola**: ver lo que viene, reordenar arrastrando, quitar, saltar, vaciar; *reproducir siguiente* y *añadir a la cola*
  (respetando el orden aleatorio).
- **Letras** sincronizadas (OpenSubsonic `getLyricsBySongId`) con auto-scroll y toque para saltar; respaldo a letras simples / LRC.
- Favoritos (estrella) en canciones y álbumes, scrobbling al servidor.
- **Aleatorio real**: reordena la cola (la actual primero) y al desactivarlo vuelve al orden previo, incluidos
  los cambios manuales. En aleatorio se puede seguir arrastrando. Desliza a la derecha = *reproducir siguiente*,
  a la izquierda = quitar de la cola.
- **Caché configurable** (256 MB–4 GB) y **precarga** de las próximas N canciones de la cola.
- **Caché de carátulas** en disco configurable (64–512 MB, 128 MB por defecto) con el espacio usado y botón para vaciarla.
- **Velocidad de reproducción** 0,5×–2,5× (podcasts), recordada entre sesiones. Año visible en canciones.
- Búsqueda local instantánea e insensible a tildes ("cancion" encuentra "Canción").
- **Credenciales cifradas** con una clave AES-256 del Android Keystore; la contraseña nunca se guarda.
- Temas: oscuro/claro/sistema, acento de la carátula, Material You o color personalizado, y negro puro (OLED).
- **Idioma**: español, inglés o el del sistema.
- **Excluir canciones de los mix**: interruptor en el menú de cada canción; las excluidas no aparecen en los mix
  ni en la continuación automática de la cola (se guarda en el dispositivo).
- **Radios por internet** (Biblioteca → Radio): las emisoras de Navidrome y las tuyas. Muestra la canción que suena
  (metadatos ICY), admite streams directos, listas .pls/.m3u y HLS, y no pasa por la caché. Los administradores
  crean, editan y borran emisoras en el servidor (en cola si no hay red); el resto de usuarios las guarda en el dispositivo.

## Stack

Kotlin · Jetpack Compose (Material 3) · Media3 ExoPlayer + MediaSessionService · OkHttp ·
kotlinx.serialization · Coil 3 · Room · WorkManager · DataStore · Navigation Compose. La UI es 100 % Compose.

## Compilar

```bash
./gradlew :app:assembleDebug
```

Requiere JDK 17+ y Android SDK 37.

## Licencia

GPL-3.0
