package com.razhalpox.iptvtablette.data

import java.io.File

class M3uResult(
    val liveCategories: List<Category>,
    val channels: List<Channel>,
    val movieCategories: List<Category>,
    val movies: List<Movie>,
    val epgUrl: String,
)

object M3uParser {
    private val attrRegex = Regex("""([\w-]+)="([^"]*)"""")
    private val videoExt = listOf(".mp4", ".mkv", ".avi", ".mov", ".m4v", ".webm")

    fun parse(file: File): M3uResult {
        val channels = ArrayList<Channel>()
        val movies = ArrayList<Movie>()
        val liveCats = LinkedHashMap<String, Category>()
        val movieCats = LinkedHashMap<String, Category>()
        var epgUrl = ""

        var attrs: Map<String, String> = emptyMap()
        var name = ""
        var pending = false

        file.bufferedReader(Charsets.UTF_8).useLines { lines ->
            for (raw in lines) {
                val line = raw.trim()
                if (line.isEmpty()) continue
                when {
                    line.startsWith("#EXTM3U") -> {
                        val a = parseAttrs(line)
                        epgUrl = (a["url-tvg"] ?: a["x-tvg-url"] ?: "").split(',').first().trim()
                    }
                    line.startsWith("#EXTINF") -> {
                        attrs = parseAttrs(line)
                        name = nameOf(line).ifBlank { attrs["tvg-name"] ?: "Sans nom" }
                        pending = true
                    }
                    line.startsWith("#") -> Unit
                    pending -> {
                        pending = false
                        val url = line
                        val group = attrs["group-title"]?.ifBlank { null } ?: "Sans catégorie"
                        val lower = url.lowercase()
                        val isVod = "/movie/" in lower || "/series/" in lower || videoExt.any { lower.substringBefore('?').endsWith(it) }
                        if (isVod) {
                            movieCats.getOrPut(group) { Category(group, group) }
                            movies.add(
                                Movie(
                                    key = "movie:m:$url", streamId = url, name = name,
                                    poster = attrs["tvg-logo"]?.ifBlank { null }, categoryId = group,
                                    rating = "", ext = "", url = url, added = 0L,
                                )
                            )
                        } else {
                            liveCats.getOrPut(group) { Category(group, group) }
                            val chno = attrs["tvg-chno"]?.toIntOrNull()
                            channels.add(
                                Channel(
                                    key = "live:m:$url", streamId = url, num = chno ?: (channels.size + 1),
                                    name = name, logo = attrs["tvg-logo"]?.ifBlank { null }, categoryId = group,
                                    epgId = (attrs["tvg-id"] ?: "").trim(), url = url,
                                    hasArchive = (attrs["catchup"] ?: attrs["tvg-rec"] ?: "").isNotBlank(),
                                    archiveDays = attrs["catchup-days"]?.toIntOrNull() ?: 0,
                                )
                            )
                        }
                    }
                }
            }
        }
        return M3uResult(liveCats.values.toList(), channels, movieCats.values.toList(), movies, epgUrl)
    }

    private fun parseAttrs(line: String): Map<String, String> {
        val m = HashMap<String, String>()
        for (match in attrRegex.findAll(line)) m[match.groupValues[1].lowercase()] = match.groupValues[2]
        return m
    }

    /** Le nom est après la première virgule située hors des guillemets. */
    private fun nameOf(line: String): String {
        var inQuotes = false
        for (i in line.indices) {
            val c = line[i]
            if (c == '"') inQuotes = !inQuotes
            else if (c == ',' && !inQuotes) return line.substring(i + 1).trim()
        }
        return ""
    }
}
