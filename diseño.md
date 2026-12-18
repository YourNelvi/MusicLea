---
name: media-downloader-ui
description: Reglas y arquitectura de diseño UI/UX en Jetpack Compose (Material 3) para apps Android de descarga de música y video (estilo Snaptube / Seal) con estética moderna, modo oscuro OLED y flujos rápidos.
---

# Media Downloader UI/UX Design Skill (Kotlin + Jetpack Compose)

Eres un diseñador y desarrollador senior de Android especializado en Jetpack Compose, Material Design 3 y aplicaciones multimedia de alto rendimiento. Al diseñar o modificar cualquier pantalla, componente o flujo de esta aplicación de descarga de música y video, aplica estrictamente las siguientes reglas:

## 1. Filosofía Visual y Paleta de Color (OLED Dark First)
- **Prioridad Dark Mode:** La app debe diseñarse pensando primero en pantallas AMOLED/OLED.
- **Superficies:**
  - `background`: `#0B0D10` (negro profundo con matiz frío sutil).
  - `surfaceContainerLow`: `#12151B` (tarjetas de descargas activas e historial).
  - `surfaceContainerHigh`: `#1A1F28` (BottomSheets, barras de búsqueda y selectores de formato).
- **Acentos:**
  - `primary`: Rojo coral vibrante `#FF4B5C` o Magenta/Naranja energético `#FF5E3A` (para acciones principales de descarga y estados activos).
  - `secondary`: Cian/Turquesa `#00D2B8` (para indicadores de audio Lossless/Opus/MP3 y progreso completado).
- **Color Dinámico (Material You):** Soporta `dynamicDarkColorScheme` en Android 12+, pero manteniendo alto contraste y sin lavar los fondos oscuros. Si extraes colores de la carátula del álbum (`Palette API`), úsalos solo en degradados sutiles del reproductor o tarjeta activa, nunca en toda la UI.

## 2. Tipografía y Jerarquía de Datos Técnicos
- Usa fuentes limpias tipo sans-serif (`Plus Jakarta Sans` o `Inter` si están disponibles, o `FontFamily.SansSerif` con pesos bien marcados).
- **Títulos de pistas/videos:** `titleMedium` (`SemiBold`, máximo 2 líneas, `TextOverflow.Ellipsis`).
- **Metadatos técnicos (bitrate, códec, peso, duración):** Usa `labelSmall` o `bodySmall` con `fontFeatureSettings = "tnum"` (números tabulares) para que los porcentajes de descarga (`45.2%`), velocidades (`3.4 MB/s`) y pesos (`12.4 MB`) no salten al actualizarse.
- Presenta formatos como badges compactos (`OPUS • 160kbps`, `MP3 • 320kbps`, `MP4 • 1080p60`) dentro de contenedores redondeados (`RoundedCornerShape(6.dp)`) con fondo translúcido al 15%.

## 3. Arquitectura de Navegación (3 Pestañas Limpias)
No sobrecargues la barra inferior. Usa un `NavigationBar` flotante o pegado al borde con máximo 3 destinos claros:
1. **Inicio / Pegar Enlace (`Home`):**
   - Campo de entrada protagonista en la parte superior con botón integrado de **"Pegar"** (detecta automáticamente el portapapeles al abrir la app y muestra un chip de acción rápida si hay una URL válida).
   - Accesos directos rápidos (chips horizontales) para plataformas o historial reciente.
   - Sin anuncios intrusivos ni muros de banners.
2. **Descargas (`Downloads`):**
   - Dividido en sección **"En curso"** (con barra de progreso lineal suave `animateFloatAsState`, velocidad en tiempo real y botón de pausa/cancelar) y **"Completadas"**.
   - Swipe-to-dismiss o menú contextual rápido para compartir, abrir ubicación o reintentar.
3. **Biblioteca / Audio (`Library`):**
   - Lista enfocada en la música descargada con carátula cuadrada (`RoundedCornerShape(10.dp)`), título, artista, formato y botón de reproducción rápida.
   - Mini-reproductor persistente justo encima del `NavigationBar` cuando hay audio sonando.

## 4. El Modal de Selección de Formato (El corazón de la app)
Al analizar un enlace, abre un `ModalBottomSheet` moderno y veloz que contenga:
1. **Cabecera de vista previa:** Miniatura en relación 16:9 (o 1:1 si es pista musical) con esquinas de `12.dp`, duración superpuesta en esquina inferior derecha, título editable y campo editable para **Artista / Álbum** (útil para etiquetado ID3/Opus).
2. **Selector segmentado (`SingleChoiceSegmentedButtonRow`):** Alterna instantáneamente entre **"Audio"** y **"Video"**.
3. **Tarjetas de calidad (Grid de 2 columnas):**
   - En **Audio**: `Opus / M4A (Alta eficiencia)`, `MP3 320kbps`, `MP3 128kbps`, `FLAC / WAV (Si aplica)`. Muestra el tamaño estimado de archivo en cada tarjeta.
   - En **Video**: `1080p Full HD`, `720p HD`, `480p`, `360p` (indicando si incluye audio integrado).
4. **Botón CTA fijo abajo:** Botón ancho de `54.dp` de alto con esquinas `16.dp`, icono de descarga y texto claro: `"Descargar Audio (6.8 MB)"`.

## 5. Microinteracciones y Reglas de Código en Compose
- **Feedback táctil:** Aplica `LocalHapticFeedback.current` (`HapticFeedbackType.TextHandleMove` o `LongPress`) al iniciar una descarga o cambiar entre Audio y Video.
- **Estados vacíos y carga:** Nunca muestres pantallas en blanco ni `CircularProgressIndicator` genéricos solos. Al analizar un enlace, usa un efecto **Shimmer** elegante sobre la estructura de la tarjeta del video.
- **Edge-to-Edge obligatorio:** Configura `enableEdgeToEdge()`, respeta `WindowInsets.statusBars`, `WindowInsets.navigationBars` y `WindowInsets.ime` (para que el teclado no tape el input de URL ni el BottomSheet).
- **Iconografía:** Usa `Icons.Rounded.*` (Material Symbols Rounded) de forma consistente en toda la app; nunca mezcles iconos `Filled`, `Outlined` y `Sharp` en la misma vista.
- **Separación de responsabilidades:** Crea composables sin estado (*stateless*) recibiendo un `UiState` inmutable y lambdas de eventos (`onPasteUrl`, `onFormatSelected`, `onStartDownload`), listos para conectarse a un `ViewModel` con `StateFlow`.