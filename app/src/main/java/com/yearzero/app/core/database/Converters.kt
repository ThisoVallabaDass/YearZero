package com.yearzero.app.core.database

import androidx.room.TypeConverter
import java.time.LocalDate

class Converters {
    /** Stored as ISO yyyy-MM-dd so rows sort and read naturally in SQLite. */
    @TypeConverter
    fun localDateToString(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun stringToLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)
}
