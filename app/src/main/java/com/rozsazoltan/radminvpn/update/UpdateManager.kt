package com.rozsazoltan.radminvpn.update

import android.content.Context
import androidx.core.content.pm.PackageInfoCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

enum class UpdateError {
    NETWORK,
    NOT_FOUND,
    NO_APK,
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Checked(val release: ReleaseInfo, val decision: UpdateDecision) : UpdateState
    data class PrReady(val release: ReleaseInfo, val prNumber: Int) : UpdateState
    data class Failed(val error: UpdateError, val prNumber: Int? = null) : UpdateState
}

/** Checks GitHub releases. APK downloads and installation stay with the browser or Obtainium. */
class UpdateManager(context: Context) {
    private val app = context.applicationContext
    private val mutex = Mutex()
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    fun reset() {
        _state.value = UpdateState.Idle
    }

    suspend fun check(channel: UpdateChannel) = withContext(Dispatchers.IO) {
        mutex.withLock {
            _state.value = UpdateState.Checking
            _state.value = try {
                val text = readText("$API/releases?per_page=30")
                val release = Updates.pick(Updates.parseReleases(text), channel)
                if (release == null) {
                    UpdateState.Failed(UpdateError.NOT_FOUND)
                } else {
                    val (name, code) = installedVersion()
                    UpdateState.Checked(release, Updates.decideUpdate(release, name, code))
                }
            } catch (_: FileNotFoundException) {
                UpdateState.Failed(UpdateError.NOT_FOUND)
            } catch (_: JSONException) {
                UpdateState.Failed(UpdateError.NETWORK)
            } catch (_: IOException) {
                UpdateState.Failed(UpdateError.NETWORK)
            }
        }
    }

    suspend fun checkPr(number: Int) = withContext(Dispatchers.IO) {
        mutex.withLock {
            _state.value = UpdateState.Checking
            _state.value = try {
                val text = readText("$API/releases/tags/pr-$number")
                val release = Updates.parseReleaseObject(text)
                when {
                    release.draft -> UpdateState.Failed(UpdateError.NOT_FOUND, number)
                    release.apkAsset == null -> UpdateState.Failed(UpdateError.NO_APK, number)
                    else -> UpdateState.PrReady(release, number)
                }
            } catch (_: FileNotFoundException) {
                UpdateState.Failed(UpdateError.NOT_FOUND, number)
            } catch (_: JSONException) {
                UpdateState.Failed(UpdateError.NETWORK, number)
            } catch (_: IOException) {
                UpdateState.Failed(UpdateError.NETWORK, number)
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun installedVersion(): Pair<String, Long> {
        val info = app.packageManager.getPackageInfo(app.packageName, 0)
        return (info.versionName ?: "") to PackageInfoCompat.getLongVersionCode(info)
    }

    private fun readText(url: String): String = withConnection(url) { connection ->
        val bytes = connection.inputStream.use { readLimited(it, MAX_JSON_BYTES) }
        bytes.toString(Charsets.UTF_8)
    }

    private fun readLimited(input: java.io.InputStream, maxBytes: Long): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        var total = 0L
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > maxBytes) throw IOException("Response too large")
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    private fun <T> withConnection(url: String, block: (HttpURLConnection) -> T): T {
        val connection = open(url)
        try {
            return block(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String): HttpURLConnection {
        var current = URL(url)
        repeat(MAX_REDIRECTS + 1) { attempt ->
            val connection = (current.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "RadminVPN-for-Android")
                setRequestProperty("Accept", JSON_ACCEPT)
            }
            val code = connection.responseCode
            when {
                code in 200..299 -> return connection
                code in 300..399 -> {
                    val location = connection.getHeaderField("Location")
                    connection.disconnect()
                    if (location.isNullOrBlank()) throw IOException("Redirect without Location")
                    if (attempt == MAX_REDIRECTS) throw IOException("Too many redirects")
                    current = URL(current, location)
                }
                code == 404 -> {
                    connection.disconnect()
                    throw FileNotFoundException("HTTP 404")
                }
                else -> {
                    connection.disconnect()
                    throw IOException("HTTP $code")
                }
            }
        }
        throw IOException("Too many redirects")
    }

    private companion object {
        const val API = "https://api.github.com/repos/rozsazoltan/radminvpn-for-android"
        const val JSON_ACCEPT = "application/vnd.github+json"
        const val MAX_REDIRECTS = 5
        const val MAX_JSON_BYTES = 2L * 1024 * 1024
    }
}
