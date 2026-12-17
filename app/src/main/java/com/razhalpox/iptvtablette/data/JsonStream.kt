package com.razhalpox.iptvtablette.data

import android.util.JsonReader
import android.util.JsonToken
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStreamReader

/**
 * Lecture « au fil de l'eau » des grosses listes Xtream (des dizaines de milliers d'éléments)
 * sans tout charger en mémoire. On ne garde que les champs demandés, toujours en texte.
 */
object JsonStream {

    fun readList(file: File, keep: Set<String>, onItem: (Map<String, String>) -> Unit) {
        if (!file.exists() || file.length() == 0L) return
        JsonReader(InputStreamReader(BufferedInputStream(FileInputStream(file), 64 * 1024), Charsets.UTF_8)).use { r ->
            r.isLenient = true
            when (r.peek()) {
                JsonToken.BEGIN_ARRAY -> {
                    r.beginArray()
                    while (r.hasNext()) {
                        if (r.peek() == JsonToken.BEGIN_OBJECT) onItem(readFlat(r, keep)) else r.skipValue()
                    }
                    r.endArray()
                }
                JsonToken.BEGIN_OBJECT -> {
                    // Certains serveurs renvoient un objet { "0": {...}, "1": {...} }
                    r.beginObject()
                    while (r.hasNext()) {
                        r.nextName()
                        if (r.peek() == JsonToken.BEGIN_OBJECT) onItem(readFlat(r, keep)) else r.skipValue()
                    }
                    r.endObject()
                }
                else -> r.skipValue()
            }
        }
    }

    private fun readFlat(r: JsonReader, keep: Set<String>): Map<String, String> {
        val m = HashMap<String, String>(keep.size * 2)
        r.beginObject()
        while (r.hasNext()) {
            val name = r.nextName()
            if (name !in keep) {
                r.skipValue()
                continue
            }
            when (r.peek()) {
                JsonToken.STRING, JsonToken.NUMBER -> m[name] = r.nextString()
                JsonToken.BOOLEAN -> m[name] = r.nextBoolean().toString()
                JsonToken.NULL -> r.nextNull()
                else -> r.skipValue()
            }
        }
        r.endObject()
        return m
    }
}
