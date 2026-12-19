package com.musiclea.app.domain.engine

/**
 * Why an attempt failed, in the words the app shows.
 *
 * The code is what the rest of the app reasons about: a session problem is answered with a
 * session, a network problem is answered with a retry, and a source that simply refuses stays a
 * plain failure. The sentence is the only part the user ever reads, so it never carries the
 * engine's own text.
 */
enum class DownloadErrorCode(val message: String) {
    INVALID_URL("Ese enlace no parece válido."),
    UNSUPPORTED_SITE("Esa plataforma o enlace no es compatible."),
    EXTRACTION_FAILED("No se pudo leer la información del contenido."),
    LOGIN_REQUIRED("Este contenido necesita una sesión autorizada."),
    AUTH_REQUIRED("Este contenido necesita una sesión autorizada."),
    AUTH_NOT_SUPPORTED("No hay un método de autenticación compatible para esta plataforma."),
    AUTH_INVALID("La sesión configurada no es válida."),
    AUTH_EXPIRED("La sesión expiró; renuévala o vuelve a importar tus credenciales."),
    AUTH_CANCELED("Se canceló la autenticación."),
    OAUTH_FAILED("No se pudo completar la autorización de la plataforma."),
    OAUTH_REVOKED("Se revocó la autorización de la cuenta."),
    PRIVATE_OR_UNAVAILABLE("El contenido es privado, no está disponible o no se puede acceder."),
    FORMAT_UNAVAILABLE("La calidad o el formato seleccionado ya no está disponible."),
    NETWORK_ERROR("Revisa tu conexión e inténtalo de nuevo."),
    STORAGE_PERMISSION("No se pudo guardar el archivo en la carpeta seleccionada."),
    INSUFFICIENT_SPACE("No hay suficiente espacio disponible."),
    FFMPEG_FAILED("No se pudo procesar o combinar el archivo."),
    CANCELED("Descarga cancelada."),
    ENGINE_OUTDATED("El motor necesita actualizarse."),
    ;

    /**
     * Whether the failure is about the session and not about the content itself.
     *
     * These are the codes a session can answer: the app says what is missing instead of showing
     * a dead end. A private or unavailable video is not one of them, because no session of the
     * user's own makes it public.
     */
    val needsSession: Boolean
        get() = this == LOGIN_REQUIRED ||
            this == AUTH_REQUIRED ||
            this == AUTH_INVALID ||
            this == AUTH_EXPIRED ||
            this == AUTH_NOT_SUPPORTED
}
