package com.musiclea.app.ui.home

import com.musiclea.app.domain.engine.OutputType

/**
 * Which kind of download the home screen is set up for.
 *
 * The two are separate sections because they are separate decisions: a song and a video are
 * asked for in different ways, they carry different choices and they land in different
 * collections.
 *
 * @property label the name of the section, as the switch shows it.
 * @property description what a screen reader announces for the section.
 */
enum class HomeMode(val label: String, val description: String) {
    AUDIO(label = "AUDIO", description = "Descargar audio"),
    VIDEO(label = "VIDEO", description = "Descargar video"),
}

/** The medium this section produces. */
val HomeMode.outputType: OutputType
    get() = when (this) {
        HomeMode.AUDIO -> OutputType.AUDIO
        HomeMode.VIDEO -> OutputType.VIDEO
    }
