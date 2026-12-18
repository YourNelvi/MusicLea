# MusicLea

Descargador multimedia para Android enfocado en audio y video.

MusicLea descarga música y videos mediante un motor integrado basado en `yt-dlp` y `FFmpeg`, publica cada archivo terminado en las colecciones compartidas del dispositivo (`Music/MusicLea` y `Movies/MusicLea`) y lo abre en el reproductor que ya usas. La app no reproduce archivos por sí misma.

## Estado

En desarrollo activo (v1.1+).

- **Listo** — Motor de descargas de audio y video con `yt-dlp` + `FFmpeg` embebidos y actualización del motor desde la app.
- **Listo** — Descarga de canciones individuales, videos y playlists de YouTube / YouTube Music con selector de pistas.
- **Listo** — Compartir enlaces directamente desde cualquier red social o navegador hacia MusicLea.
- **Listo** — Panel de **Descargas** con progreso en tiempo real, filtros por tipo, ordenamiento y búsqueda.
- **Listo** — Apartado de **Configuración** completo en español con sesiones aisladas por plataforma, letras y actualizaciones verificadas.

## Funcionalidades

### Audio y Video
- **Descarga de audio (Opus y M4A)**: elige contenedor y perfil de calidad (`Auto`, `96`, `128`, `160`, `192`), o selecciona el flujo de audio específico que ofrece la fuente antes de descargar.
- **Descarga de video**: compatible con YouTube, TikTok, Facebook, Instagram, Pinterest y otras plataformas soportadas por `yt-dlp`, con techo de resolución configurable (`480p`, `720p`, `1080p`), selector de calidades reales disponibles en el enlace y respaldo automático para fuentes con archivo combinado (como Pinterest).
- **Extraer audio desde un video**: desde la pestaña **Video** puedes descargar directamente el audio del enlace en un toque sin cambiar de sección.
- **Subtítulos incrustados**: consulta los idiomas disponibles en el video e incrusta el subtítulo elegido dentro del archivo.

### Playlists (YouTube y YouTube Music)
- **Ventana de selección de playlist**: al detectar una playlist, se abre automáticamente un selector donde puedes marcar solo algunas canciones o descargar todas directamente.
- **Descarga secuencial y numerada**: encola cada pista en orden, incrusta el número de pista (`track`) y permite agrupar la playlist en su propia subcarpeta (`Music/MusicLea/<playlist>/`).

### Experiencia de uso y Descargas
- **Barra de progreso en tiempo real**: muestra el avance en vivo (barra lineal y porcentaje) tanto en **Inicio** como en **Descargas**, además de estado indeterminado mientras inspecciona o procesa el archivo.
- **Secciones separadas**: **Inicio** mantiene separadas las descargas recientes de **Audio** y **Video**, y limpia automáticamente la barra de enlaces al iniciar cada descarga.
- **Compartir desde cualquier red social**: recibe enlaces compartidos mediante `ACTION_SEND` (`text/*`) desde Facebook, Instagram, TikTok, Pinterest, YouTube, X o navegadores, extrayendo la URL limpia y pidiendo confirmación antes de descargar.
- **Filtros, ordenamiento y búsqueda en Descargas**: filtra por tipo (`All`, `Audio`, `Video`), ordena por fecha (**más actual a más antiguo** por defecto, o más antiguo, nombre y tamaño) y busca por nombre de archivo o artista.
- **Navegación simplificada**: barra flotante inferior con **Inicio** y **Descargas**, y acceso directo a **Configuración** (totalmente en español).

### Metadatos, Carátulas y Letras
- **Carátulas integradas**: incrusta la portada en el archivo y la recorta a un cuadrado centrado (compatible con portadas verticales como las de TikTok).
- **Limpieza automática**: elimina etiquetas de catálogo innecesarias (`genre`, `synopsis`, `purl`, `comment`) y limpia decoraciones del título y nombre de archivo (como `(Official Video)` o `- Topic`).
- **Letras sincronizadas**: soporte para obtener e incrustar letras (LRCLIB + FFmpeg) en las pistas descargadas.
- **Organización flexible**: elige estructura de carpetas (`Plana`, `Artista`, `Álbum`, `Playlist`), patrón de nombres (`Título - Artista`, `01 - Título`, `Título`), política de duplicados (`Preguntar`, `Omitir`, `Reemplazar`, `Ambos`) y límite de descargas simultáneas.

### Sesiones, Privacidad y Actualizaciones
- **Descargas públicas anónimas por defecto** y **cero escritura en Logcat** (verificado mediante test automatizado).
- **Sesiones aisladas por plataforma**: importa un archivo `cookies.txt` en formato Netscape o inicia sesión mediante WebView integrado por plataforma (YouTube Music, YouTube, Facebook, TikTok, Instagram, Pinterest, X, Reddit y Vimeo). Cada sesión se guarda en almacenamiento privado del dispositivo y nunca se comparte con otra plataforma ni se sube a servidores externos.
- **Actualizaciones de la app**: comprobación opcional contra GitHub Releases (desactivada por defecto) con verificación de integridad SHA-256 antes de ofrecer la instalación del APK.

## Compilación

Requisitos: JDK 17+ (o JBR de Android Studio) y Android SDK con plataforma 37.

```bash
./gradlew :app:assembleDebug               # compilar APK debug
./gradlew :app:testDebugUnitTest           # tests unitarios JVM
./gradlew :app:connectedDebugAndroidTest   # tests instrumentados en dispositivo conectado
```

El runtime de descargas incluye librerías nativas para `arm64-v8a` y `armeabi-v7a`. Para compilar para un emulador x86, agrega `x86_64` a `abiFilters` en `app/build.gradle.kts`.

## Licencia

MusicLea se distribuye bajo la licencia **GNU General Public License v3.0**. El texto completo está en [LICENSE](LICENSE).

### Componentes de terceros

| Componente | Licencia | Rol |
| --- | --- | --- |
| [yt-dlp](https://github.com/yt-dlp/yt-dlp) | Unlicense | Motor que extrae y descarga el contenido multimedia |
| [JunkFood02/youtubedl-android](https://github.com/JunkFood02/youtubedl-android) | GPL-3.0 | Wrapper para Android, runtime de Python y FFmpeg embebidos |

## Referencia de producto

MusicLea comenzó como un estudio de cómo funcionan [Mornye](https://github.com/mornyeapp/Mornye) y [Seal](https://github.com/junkfood02/Seal): ambos fueron analizados como productos, no como bases de código para copiar. **No se utiliza código de ninguno de los dos proyectos.**

## Descarga de contenido

MusicLea no incluye listas de proveedores ni fuentes integradas: descarga únicamente la URL que tú le entregas y guarda los archivos localmente en tu dispositivo. Eres responsable de contar con los derechos sobre el contenido que descargas y de cumplir los términos de los servicios que utilices.
