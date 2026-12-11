package org.coloralive

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.URL
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import javax.net.ssl.HttpsURLConnection

internal object ProjectUpdates {
    const val repository = "Coldtea233/ColorAlive"
    const val project = "https://github.com/$repository"
    const val releases = "$project/releases"
    private const val endpoint = "https://api.github.com/repos/$repository/releases?per_page=30"
    private val tagPattern = Regex(
        """^v?(\d+)\.(\d+)\.(\d+)(?:(?:[- .]?(preview|beta|debug)(?:[.-]?(\d+))?)|(?:[- .]?r(\d+)))?$""",
        RegexOption.IGNORE_CASE,
    )
    private val sha256Pattern = Regex("sha256:([0-9a-f]{64})", RegexOption.IGNORE_CASE)

    data class Release(
        val tag: String,
        val version: Version,
        val apkName: String? = null,
        val apkUrl: String? = null,
        val apkSize: Long = -1L,
        val apkSha256: String? = null,
    ) {
        val url: String get() = "$releases/tag/$tag"
    }

    class InvalidDownload : IOException("下载的安装包不完整或校验失败")

    data class Version(
        val major: Int, val minor: Int, val patch: Int, val preview: Int?, val revision: Int,
    ) : Comparable<Version> {
        override fun compareTo(other: Version): Int = compareValuesBy(
            this, other, { it.major }, { it.minor }, { it.patch }, { it.preview == null }, { it.preview }, { it.revision },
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
        val revision = groups[6]?.let { it.value.toIntOrNull() ?: return null } ?: 0
        return Version(major, minor, patch, preview, revision)
    }

    fun download(release: Release, destination: File, onProgress: (Long, Long) -> Unit) {
        val source = release.apkUrl ?: throw IOException("该版本没有可下载的 APK")
        destination.parentFile?.mkdirs()
        val connection = URL(source).openConnection() as HttpsURLConnection
        val partial = File.createTempFile("update-", ".part", destination.parentFile)
        try {
            connection.connectTimeout = 15000
            connection.readTimeout = 30000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "application/vnd.android.package-archive")
            connection.setRequestProperty("Accept-Encoding", "identity")
            connection.setRequestProperty("User-Agent", "ColorAlive")
            val status = connection.responseCode
            if (status != HttpsURLConnection.HTTP_OK) throw IOException("下载 APK 失败：HTTP $status")
            val responseSize = connection.getHeaderFieldLong("Content-Length", -1L)
            val totalBytes = if (release.apkSize > 0L) release.apkSize else responseSize
            val digest = MessageDigest.getInstance("SHA-256")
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
                        digest.update(buffer, 0, count)
                        downloadedBytes += count
                        if (totalBytes > 0L && downloadedBytes > totalBytes) throw InvalidDownload()
                        val now = System.nanoTime()
                        if (now - lastProgressAt >= 100_000_000L) {
                            onProgress(downloadedBytes, totalBytes)
                            lastProgressAt = now
                        }
                    }
                }
            }
            verifyDownload(partial.length(), totalBytes, digest.digest(), release.apkSha256)
            Files.move(partial.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
            onProgress(downloadedBytes, totalBytes)
        } finally {
            connection.disconnect()
            if (partial.exists()) partial.delete()
        }
    }

    internal fun verifyDownload(size: Long, expectedSize: Long, digest: ByteArray, expectedSha256: String?) {
        if (size <= 0L || (expectedSize >= 0L && size != expectedSize) ||
            (expectedSha256 != null && !digest.toHexString().equals(expectedSha256, ignoreCase = true))
        ) throw InvalidDownload()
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
                            apkName = apk?.optString("name"),
                            apkUrl = apk?.optString("browser_download_url"),
                            apkSize = apk?.optLong("size", -1L) ?: -1L,
                            apkSha256 = apk?.optString("digest")
                                ?.let { sha256Pattern.matchEntire(it)?.groupValues?.get(1) },
                        )
                    }
                }
                .maxByOrNull { it.version }
        } finally {
            connection.disconnect()
        }
    }

    private fun selectApk(assets: JSONArray): JSONObject? {
        val candidates = (0 until assets.length())
            .mapNotNull { assets.optJSONObject(it) }
            .filter { asset ->
                val name = asset.optString("name")
                val url = asset.optString("browser_download_url")
                name.endsWith(".apk", ignoreCase = true) && url.startsWith("https://") &&
                    asset.optString("state", "uploaded") == "uploaded"
            }
        return candidates
            .sortedWith(
                compareByDescending<JSONObject> { asset ->
                    val lower = asset.optString("name").lowercase()
                    when {
                        "arm64" in lower || "aarch64" in lower -> 3
                        "universal" in lower -> 2
                        else -> 1
                    }
                }.thenByDescending { "debug" in it.optString("name").lowercase() },
            )
            .firstOrNull()
    }
}
