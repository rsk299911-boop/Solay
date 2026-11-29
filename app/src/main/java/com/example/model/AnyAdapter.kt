package com.example.model

import com.squareup.moshi.FromJson
import com.squareup.moshi.ToJson

class AnyAdapter {
    @FromJson
    fun fromJson(reader: com.squareup.moshi.JsonReader): Any? {
        return reader.readJsonValue()
    }

    @ToJson
    fun toJson(writer: com.squareup.moshi.JsonWriter, value: Any?) {
        // Simple fallback
        writer.value(value?.toString())
    }
}
