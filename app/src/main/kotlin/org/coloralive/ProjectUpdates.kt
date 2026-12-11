package org.coloralive

import org.json.JSONArray
import java.io.File
import java.io.IOException
import java.net.URL
import javax.net.ssl.HttpsURLConnection

internal object ProjectUpdates {
    const val repository = "Coldtea233/ColorAlive"
    const val project = "https://github.com/$repository"
    const val releases = "$project/releases"
    private const val endpoint = "https://api.github.com/repos/$repository/releases?per_page=30"
    private val tagPattern = Regex(
        """^v?(\d+)\.(\d+)\.(\d+)(?:[- .]?(preview|beta|debug)(?:[.-]?(\d+))?)?$""",
        RegexOption.IGNORE_CASE,
    )

    data class Release(
        val tag: String,
        val version: Version,
        val apkName: String? = null,
        val apkUrl: String? = null,
    ) {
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

    fun download(release: Release, destination: File, onProgress: (Long, Long) -> Unit) {
        val source = release.apkUrl ?: throw IOException("该版本没有可下载的 APK")
        destination.parentFile?.mkdirs()
        val partial = File(destination.parentFile, "${destination.name}.part")
        if (partial.exists()) partial.delete()
        val connection = URL(source).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "application/vnd.android.package-archive")
            connection.setRequestProperty("User-Agent", "ColorAlive")
            val status = connection.responseCode
            if (status !in 200..299) throw IOException("下载 APK 失败：HTTP $status")
            val totalBytes = connection.getHeaderFieldLong("Content-Length", -1L)
            var downloadedBytes = 0L
            var lastProgressAt = 0L
            onProgress(downloadedBytes, totalBytes)
            connection.inputStream.buffered().use { input ->
                partial.outputStream().buffered().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        downloadedBytes += count
                        val now = System.nanoTime()
                        if (now - lastProgressAt >= 100_000_000L) {
                            onProgress(downloadedBytes, totalBytes)
                            lastProgressAt = now
                        }
                    }
                }
            }
            onProgress(downloadedBytes, totalBytes)
            if (!partial.isFile || partial.length() == 0L) {
                throw IOException("下载的 APK 为空")
            }
            if (destination.exists()) destination.delete()
            if (!partial.renameTo(destination)) {
                partial.copyTo(destination, overwrite = true)
                partial.delete()
            }
        } finally {
            connection.disconnect()
            if (partial.exists()) partial.delete()
        }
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
                    version(tag)?.let { parsed ->
                        val apk = entry.optJSONArray("assets")
                            ?.let(::selectApk)
                        Release(
                            tag = tag,
                            version = parsed,
                            apkName = apk?.first,
                            apkUrl = apk?.second,
                        )
                    }
                }
                .maxByOrNull { it.version }
        } finally {
            connection.disconnect()
        }
    }

    private fun selectApk(assets: JSONArray): Pair<String, String>? {
        val candidates = (0 until assets.length())
            .mapNotNull { assets.optJSONObject(it) }
            .mapNotNull { asset ->
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url")
                if (name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://")) {
                    name to url
                } else {
                    null
                }
            }
        return candidates
            .sortedWith(
                compareByDescending<Pair<String, String>> { (name, _) ->
                    val lower = name.lowercase()
                    when {
                        "arm64" in lower || "aarch64" in lower -> 3
                        "universal" in lower -> 2
                        else -> 1
                    }
                }.thenByDescending { (name, _) -> "debug" in name.lowercase() },
            )
            .firstOrNull()
    }
}
