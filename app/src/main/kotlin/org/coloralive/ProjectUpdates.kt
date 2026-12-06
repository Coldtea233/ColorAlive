package org.coloralive

import org.json.JSONArray
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal object ProjectUpdates {
    const val repository = "Coldtea233/ColorAlive"
    const val project = "https://github.com/$repository"
    const val releases = "$project/releases"
    private const val endpoint = "https://api.github.com/repos/$repository/releases?per_page=30"
    private val tagPattern = Regex("""v?(\d+)\.(\d+)\.(\d+)(?:-(preview)(?:[.-](\d+))?)?""")

    data class Release(val tag: String, val version: Version) {
        val url: String get() = "$releases/tag/$tag"
    }

    data class Version(val major: Int, val minor: Int, val patch: Int, val preview: Int?) : Comparable<Version> {
        override fun compareTo(other: Version): Int = compareValuesBy(
            this, other, { it.major }, { it.minor }, { it.patch }, { it.preview == null }, { it.preview },
        )
    }

    fun version(tag: String): Version? {
        val groups = tagPattern.matchEntire(tag)?.groups ?: return null
        val major = groups[1]?.value?.toIntOrNull() ?: return null
        val minor = groups[2]?.value?.toIntOrNull() ?: return null
        val patch = groups[3]?.value?.toIntOrNull() ?: return null
        val preview = when {
            groups[4] == null -> null
            groups[5] == null -> 0
            else -> groups[5]?.value?.toIntOrNull() ?: return null
        }
        return Version(major, minor, patch, preview)
    }

    fun latest(): Release? {
        val connection = URL(endpoint).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 8000
            connection.readTimeout = 8000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            connection.setRequestProperty("User-Agent", "ColorAlive")
            val status = connection.responseCode
            if (status != HttpsURLConnection.HTTP_OK) throw IOException("GitHub HTTP $status")
            val entries = connection.inputStream.bufferedReader(Charsets.UTF_8).use { JSONArray(it.readText()) }
            return (0 until entries.length()).asSequence()
                .mapNotNull { entries.optJSONObject(it) }
                .filterNot { it.optBoolean("draft") }
                .mapNotNull { entry ->
                    val tag = entry.optString("tag_name")
                    version(tag)?.let { Release(tag, it) }
                }
                .maxByOrNull { it.version }
        } finally {
            connection.disconnect()
        }
    }
}
