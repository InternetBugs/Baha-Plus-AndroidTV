package app.bahaplus.tv.data

import app.bahaplus.tv.core.AppUpdates
import app.bahaplus.tv.core.UpdateCheckResult
import app.bahaplus.tv.core.readBytesLimited
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

internal class GitHubReleaseClient(
    private val openConnection: () -> HttpURLConnection = {
        URL(AppUpdates.latestReleaseApi).openConnection() as HttpURLConnection
    }
) {
    @Volatile private var closed = false
    @Volatile private var connection: HttpURLConnection? = null

    fun check(currentVersion: String): UpdateCheckResult = runCatching {
        check(!closed)
        val request = openConnection()
        connection = request
        try {
            check(!closed)
            request.connectTimeout = 8000
            request.readTimeout = 8000
            request.instanceFollowRedirects = false
            request.useCaches = false
            request.setRequestProperty("Accept", "application/vnd.github+json")
            request.setRequestProperty("User-Agent", "BahaPlusTV/$currentVersion")
            request.setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
            when (request.responseCode) {
                HttpURLConnection.HTTP_NOT_FOUND -> UpdateCheckResult.UpToDate
                HttpURLConnection.HTTP_OK -> {
                    val limit = 1024 * 1024
                    require(request.contentLength <= limit)
                    val json = request.inputStream.use { stream ->
                        stream.readBytesLimited(limit, {
                            check(!closed && !Thread.currentThread().isInterrupted)
                        }).toString(Charsets.UTF_8)
                    }
                    AppUpdates.evaluate(currentVersion, JSONObject(json))
                }
                else -> UpdateCheckResult.Failed
            }
        } finally {
            request.disconnect()
            connection = null
        }
    }.getOrDefault(UpdateCheckResult.Failed)

    fun close() {
        closed = true
        connection?.disconnect()
    }
}
