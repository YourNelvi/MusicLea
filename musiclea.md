---
name: media-ui-designer
description: Diseña interfaces de usuario modernas, minimalistas y expresivas en Jetpack Compose (Material 3) para aplicaciones de música y descarga multimedia, evitando la saturación visual.
---

# Media & Downloader UI Design Skill (Jetpack Compose / Material 3)

## 1. Principios de Arquitectura Visual
- **Minimalismo Funcional y Revelación Progresiva:** Nunca muestres más de 3 acciones visibles simultáneamente en una tarjeta o pantalla principal. Toda configuración técnica (formatos Opus/MP4, bitrates, resoluciones, rutas de guardado) debe ocultarse por defecto dentro de un `ModalBottomSheet` o `DropdownMenu` bajo demanda.
- **Respiración y Espaciado (*Edge-to-Edge*):** Implementa `enableEdgeToEdge()` y gestiona `WindowInsets`. Usa márgenes externos generosos (`16.dp` a `20.dp`) y separación entre bloques de `12.dp` a `16.dp`.
- **Cero Líneas Divisoras Innecesarias:** Evita el uso de `HorizontalDivider` para separar elementos de lista o tarjetas. Usa contraste tonal entre contenedores (`surfaceContainerLow` para fondos de lista y `surfaceContainerHigh` para tarjetas activas).

## 2. Sistema de Color y Estética Atmosférica
- **Layered Dark Mode:** No uses negro puro (`#000000`) como fondo base. Construye profundidad visual escalando tonos oscuros (`surface` -> `surfaceContainer` -> `surfaceContainerHigh`).
- **Color Dinámico Basado en Contenido:** Al mostrar carátulas de álbumes o miniaturas de video en detalle/reproducción, extrae el color dominante (`Palette` API o tonos derivados) y aplícalo como un degradado radial sutil (`Brush.verticalGradient` con `alpha = 0.18f` a `0.25f`) en el fondo superior de la pantalla.
- **Jerarquía de Acento Único:** Reserva `MaterialTheme.colorScheme.primary` exclusivamente para la acción principal de cada vista (botón Play/Pausa, botón Descargar y barra de progreso activa). Los controles secundarios deben usar `onSurfaceVariant` o contenedores tonales (`secondaryContainer`).

## 3. Patrones de Componentes en Jetpack Compose
- **Mini-Reproductor Flotante (*Floating Pill Player*):** En lugar de una barra inferior rígida de ancho completo, usa una cápsula flotante (`RoundedCornerShape(16.dp)` o `24.dp`) elevada sobre la `NavigationBar` con `padding(horizontal = 12.dp, vertical = 8.dp)`. Debe contener únicamente: carátula cuadrada redondeada (`40.dp`), título con `basicMarquee()`, botón Play/Pausa y una barra de progreso lineal ultradelgada (`2.dp`) integrada en el borde inferior.
- **Indicadores de Descarga Discretos:** No satures las listas con barras de progreso gruesas ni textos largos de porcentaje. Superpón un `CircularProgressIndicator` (`strokeWidth = 2.5.dp`) directamente sobre la miniatura o el botón de acción de la tarjeta mientras descarga, transicionando con `AnimatedContent` a un ícono de verificación al finalizar.
- **Navegación Limitada:** Mantén un máximo de 3 destinos en la barra de navegación inferior (`Explorar/Enlaces`, `Biblioteca`, `Descargas`). Usa un `BadgedBox` minimalista en la pestaña de descargas solo cuando existan tareas activas en cola.
- **Tipografía con Contraste:** Usa pesos marcados (`FontWeight.SemiBold` o `Bold`) en `titleMedium` / `titleLarge` para títulos de pistas o videos, contrastados con `labelMedium` en `colorScheme.onSurfaceVariant` para metadatos técnicos (duración, formato, tamaño).

## 4. Microinteracciones y Fluidez
- **Feedback Táctil Visual:** Aplica una ligera escala al presionar tarjetas o botones principales usando `animateFloatAsState` con `Modifier.graphicsLayer { scaleX = scale; scaleY = scale }`.
- **Transiciones Suaves:** Usa `AnimatedVisibility` y `animateContentSize()` cada vez que aparezca un campo de pegado de enlace, cambie el estado de una descarga o se expanda información adicional.

## 5. Reglas Estrictas al Generar Código
1. Utiliza siempre tokens de `MaterialTheme.colorScheme` y `MaterialTheme.typography`; nunca hardcodees colores hexadecimales ni tamaños de fuente fijos dentro de los `@Composable`.
2. Incluye siempre un `@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES)` para validar la estética en modo oscuro.
3. Prioriza componentes reutilizables, limpios y desacoplados del ViewModel (pasando estado y lambdas de eventos).