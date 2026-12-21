package com.yearzero.app.core.database

import androidx.room.TypeConverter
import java.time.LocalDate
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive

class Converters {
    /** Stored as ISO yyyy-MM-dd so rows sort and read naturally in SQLite. */
    @TypeConverter
    fun localDateToString(value: LocalDate?): String? = value?.toString()

    @TypeConverter
    fun stringToLocalDate(value: String?): LocalDate? = value?.let(LocalDate::parse)

    /** Stored as a JSON array. */
    @TypeConverter
    fun stringListToJson(value: List<String>): String = JsonArray(value.map { JsonPrimitive(it) }).toString()

    @TypeConverter
    fun jsonToStringList(value: String): List<String> = Json.parseToJsonElement(value).jsonArray.map { it.jsonPrimitive.content }
}
