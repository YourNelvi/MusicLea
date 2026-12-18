package com.musiclea.app.domain.engine

/**
 * An audio stream the source offers for a track.
 *
 * The source usually sends one stream per codec, at a bitrate it chose and never publishes as a
 * menu. Reading them from the preview lets the user pin the one the file should come from instead
 * of trusting the app to pick the best one.
 *
 * @property formatId the engine's own identifier for the stream, used to ask for exactly this one.
 * @property codec short name of the audio codec, in lower case: `opus`, `aac`, or whatever else the
 *   source sends.
 * @property bitrateKbps what the source declares, when it declares anything. Zero and absent both
 *   become null: an unknown bitrate is not a zero-bitrate stream.
 */
data class AudioStream(
    val formatId: String,
    val codec: String,
    val bitrateKbps: Int?,
)
