package com.musiclea.app.platform

/**
 * What a stretch of downloads has produced so far, as one notification instead of one per song.
 *
 * A playlist of a hundred songs used to leave a hundred notifications behind. The counts are kept
 * here and the same notification is rewritten as results arrive.
 */
internal data class ResultTally(
    val completed: Int = 0,
    val failed: Int = 0,
    val lastDetail: String? = null,
) {
    val total: Int get() = completed + failed

    fun withCompleted(detail: String): ResultTally =
        copy(completed = completed + 1, lastDetail = detail)

    fun withFailed(detail: String): ResultTally =
        copy(failed = failed + 1, lastDetail = detail)

    /** The first line: the result itself when there is one, the count when there are several. */
    fun headline(): String = when {
        total <= 1 && failed == 1 -> "Error en la descarga"
        total <= 1 -> "Descarga completada"
        failed == 0 -> "$completed descargas completadas"
        completed == 0 -> "$failed descargas con error"
        else -> "Descargas terminadas"
    }

    /** The second line: the song for a single result, the split for several. */
    fun detail(): String = when {
        total <= 1 -> lastDetail.orEmpty()
        else -> listOfNotNull(
            "$completed completadas".takeIf { completed > 0 },
            "$failed con error".takeIf { failed > 0 },
        ).joinToString(" \u00b7 ")
    }
}
