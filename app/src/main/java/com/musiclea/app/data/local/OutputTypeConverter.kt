package com.musiclea.app.data.local

import androidx.room.TypeConverter
import com.musiclea.app.domain.engine.OutputType

/**
 * Stores [OutputType] as its own name.
 *
 * An unknown name resolves to [OutputType.AUDIO] instead of throwing: a row written by a newer
 * build must stay readable by an older one, and every attempt made before this column existed
 * was an audio download.
 */
class OutputTypeConverter {

    @TypeConverter
    fun fromOutputType(type: OutputType): String = type.name

    @TypeConverter
    fun toOutputType(value: String): OutputType =
        runCatching { OutputType.valueOf(value) }.getOrDefault(OutputType.AUDIO)
}
