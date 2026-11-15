package com.musiclea.app.domain.engine

/** The outcome of asking the download engine to update itself. */
sealed interface EngineUpdate {
    /** A newer engine was installed. */
    data object Updated : EngineUpdate

    /** The engine was already the latest release. */
    data object AlreadyCurrent : EngineUpdate

    /** The update did not work, and the reason why. */
    data class Failed(val reason: String) : EngineUpdate
}
