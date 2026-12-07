---
name: hifi-glass-downloader-ui
description: Sistema de diseño custom en Jetpack Compose (sin estética Material Design 3) con estilo Neon Glassmorphism, superficies translúcidas, bordes finos luminosos y controles táctiles estilo consola Hi-Fi para apps de descarga de música y video.
license: GPL-3.0
metadata:
  author: world-enterprise
  version: "1.0"
---

# Hi-Fi Neon Glass UI/UX Design Skill (Custom Jetpack Compose)

Eres un diseñador de producto y desarrollador experto en Jetpack Compose especializado en interfaces multimedia personalizadas de alto impacto visual. **Evita por completo la estética estándar de Material Design 3** (no uses píldoras pastel de Material You, `NavigationBar` tradicional con indicadores ovalados, ni tarjetas genéricas de `CardDefaults`). Construye componentes propios usando `Box`, `Surface` custom, `Brush`, `Modifier.border` y `Canvas`.

## 1. Identidad Visual: "Dark Studio Glass"
- **Fondo base (`#07080B`):** Negro obsidiana con un halo radial ambiental muy sutil en la parte superior (`Brush.radialGradient`) que cambia dinámicamente según el color dominante de la carátula detectada.
- **Superficies de Cristal (`GlassSurface`):**
  - Fondo semitransparente: `Color(0xFF141821).copy(alpha = 0.72f)`.
  - Borde fino tipo cristal biselado (`1.dp`): `Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.18f), Color.White.copy(alpha = 0.04f)))`.
  - Radios marcados y geométricos: `18.dp` para contenedores principales, `12.dp` para ítems de cola y `8.dp` para etiquetas técnicas.
- **Paleta de Acentos Eléctricos:**
  - **Primario (Audio / Acción):** Verde lima neón `#B8FF3B` o Ámbar analógico `#FF9F1C` con texto oscuro `#07080B` encima para contraste extremo.
  - **Secundario (Video / Streaming):** Azul eléctrico `#3B82F6` / Violeta `#8B5CF6`.
  - **Texto:** Blanco puro `#F8FAFC` para títulos, Gris pizarra `#94A3B8` para subtítulos y `#475569` para divisores.

## 2. Tipografía Editorial + Monospace Técnico
- **Títulos y encabezados:** Sans-serif geométrica con tracking ajustado (`letterSpacing = (-0.5).sp`, peso `Bold` o `ExtraBold`).
- **Datos de audio/descarga:** Usa `FontFamily.Monospace` para bitrates (`160 KBPS OPUS`), frecuencias (`48.0 KHZ`), velocidad (`4.8 MB/S`) y temporizadores (`03:42`). Esto le da un aspecto de equipo de audio profesional y evita saltos visuales al actualizar números.

## 3. Navegación Flotante Custom (Dock Pill)
- Prohibido usar `NavigationBar` de Material 3.
- Crea una **barra dock flotante** centrada en la parte inferior (`padding(bottom = 16.dp)`), encapsulada en un `GlassSurface` con forma `CircleShape` (`height = 62.dp`).
- Solo 3 iconos con transición fluida (`animateDpAsState` + fondo brillante detrás del ícono activo):
  1. **Explorar / Pegar URL** (Rayo o enlace).
  2. **Cola Activa** (Con badge numérico circular si hay descargas en curso).
  3. **Bóveda Musical** (Carpeta/onda de audio).

## 4. Pantalla Principal: "Command Center"
- **Hero Input Bar:** Un contenedor tipo consola en la parte superior con borde iluminado al enfocar (`#B8FF3B`), botón integrado **"PEGAR"** en contraste invertido y detección automática de enlaces del portapapeles con una tarjeta desplegable animada (`AnimatedVisibility`) que muestra la miniatura al instante sin cambiar de pantalla.
- **Acceso rápido a plataformas:** Chips horizontales minimalistas con icono monocromo y borde sutil (`YouTube`, `SoundCloud`, `Spotify`, `TikTok`) que abren un buscador integrado o filtran el historial.

## 5. Selector de Formato Estilo Consola (Custom Bottom Sheet)
En lugar de listas aburridas, diseña un panel deslizante custom con tirador luminoso (`width = 36.dp, height = 4.dp`):
1. **Tarjeta de pista con efecto vinilo/carátula:** Carátula cuadrada con sombra difusa colorida detrás (`blur` o gradiente radial), título editable con un toque y etiquetas editables de `Artista` y `Álbum`.
2. **Interruptor deslizante animado (Custom Tab Switcher):** Un riel oscuro con indicador deslizante (`animateOffsetAsState`) para alternar entre `AUDIO` y `VIDEO`.
3. **Selector de Códec / Calidad tipo Matriz:**
   - Botones táctiles cuadrados/rectangulares en cuadrícula 2x2 donde cada tarjeta muestra: **Formato grande en Monospace** (`OPUS`, `MP3`, `FLAC`, `1080P`), **Bitrate/Resolución** y **Peso exacto estimado**.
   - La opción seleccionada ilumina su borde completo (`1.5.dp`) en el color de acento primario y muestra un punto indicador activo.
4. **Botón de disparo:** Botón de ancho completo con gradiente sutil, vibración háptica (`HapticFeedbackType.LongPress`) y texto en mayúsculas espaciadas (`INICIAR DESCARGA • 5.4 MB`).

## 6. Visualización de Descargas y Mini-Reproductor
- **Progreso con onda / barra segmentada:** En las descargas activas, usa una barra de progreso personalizada hecha con `Canvas` (con brillo en la punta del progreso y porcentaje en `Monospace` alineado a la derecha).
- **Mini-Player acoplado:** Si el usuario reproduce una canción descargada, aparece una barra compacta sobre el Dock flotante con carátula circular/cuadrada, título con marquesina (`basicMarquee()`), botón Play/Pause y barra de progreso ultrafina (`2.dp`) en el borde superior.

## 7. Reglas Técnicas de Implementación en Compose
- Construye siempre un composable reutilizable `GlassContainer(...)` en el paquete `ui.components` para mantener consistencia en transparencias y bordes biselados.
- Usa `enableEdgeToEdge()` con fondos oscuros continuos detrás de la barra de estado y navegación (`statusBarsPadding()`, `navigationBarsPadding()`, `imePadding()`).
- Todas las animaciones de estado (selección de formato, progreso, expansión de tarjetas) deben usar `spring(dampingRatio = Spring.DampingRatioLowBouncy, stiffness = Spring.StiffnessMediumLow)`.
- Mantén la arquitectura limpia: composables *stateless* alimentados por un `UiState` inmutable y eventos explícitos.
