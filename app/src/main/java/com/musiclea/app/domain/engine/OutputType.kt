package com.musiclea.app.domain.engine

/**
 * What kind of media a download produces.
 *
 * The medium travels with the request because it decides the engine arguments, the settings
 * the screen offers and the collection the finished file lands in: a video never goes to the
 * music collection.
 */
enum class OutputType {
    AUDIO,
    VIDEO,
}
