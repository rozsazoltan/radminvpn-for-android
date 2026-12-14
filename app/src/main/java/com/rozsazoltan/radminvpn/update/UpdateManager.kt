package com.rozsazoltan.radminvpn.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.content.FileProvider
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
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

enum class UpdateError {
    NETWORK,
    NOT_FOUND,
    NO_APK,
    CHECKSUM,
    DOWNLOAD,
    INSTALL,
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data class Checked(val release: ReleaseInfo, val decision: UpdateDecision) : UpdateState
    data class Downloading(val label: String) : UpdateState
    data class Verifying(val label: String) : UpdateState
    data class PermissionRequired(
        val release: ReleaseInfo,
        val label: String,
        val prNumber: Int? = null,
    ) : UpdateState
    data class Ready(val release: ReleaseInfo, val label: String) : UpdateState
    data class Failed(val error: UpdateError, val prNumber: Int? = null) : UpdateState
}

/** Checks GitHub releases and installs verified APKs through the system package installer. */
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
                val text = readText("$API/releases?per_page=30", JSON_ACCEPT, MAX_JSON_BYTES)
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

    suspend fun install(release: ReleaseInfo, prNumber: Int? = null) = withContext(Dispatchers.IO) {
        mutex.withLock {
            installLocked(release, label(release, prNumber), prNumber)
        }
    }

    suspend fun installPr(number: Int) = withContext(Dispatchers.IO) {
        mutex.withLock {
            val fallbackLabel = "PR #$number (0.0.0)"
            _state.value = UpdateState.Downloading(fallbackLabel)
            try {
                val text = readText("$API/releases/tags/pr-$number", JSON_ACCEPT, MAX_JSON_BYTES)
                val release = Updates.parseReleaseObject(text)
                if (release.draft) {
                    _state.value = UpdateState.Failed(UpdateError.NOT_FOUND, number)
                } else {
                    installLocked(release, fallbackLabel, number)
                }
            } catch (_: FileNotFoundException) {
                _state.value = UpdateState.Failed(UpdateError.NOT_FOUND, number)
            } catch (_: JSONException) {
                _state.value = UpdateState.Failed(UpdateError.NETWORK, number)
            } catch (_: IOException) {
                _state.value = UpdateState.Failed(UpdateError.NETWORK, number)
            }
        }
    }

    private fun installLocked(release: ReleaseInfo, label: String, prNumber: Int?) {
        val apk = release.apkAsset
        if (apk == null) {
            _state.value = UpdateState.Failed(UpdateError.NO_APK, prNumber)
            return
        }
        val sums = release.sumsAsset
        if (sums == null) {
            _state.value = UpdateState.Failed(UpdateError.CHECKSUM, prNumber)
            return
        }
        _state.value = UpdateState.Downloading(label)
        val sumsText = try {
            readText(sums.url, TEXT_ACCEPT, MAX_SUMS_BYTES)
        } catch (_: IOException) {
            _state.value = UpdateState.Failed(UpdateError.DOWNLOAD, prNumber)
            return
        }
        val expected = Updates.sha256For(sumsText, apk.name)
        if (expected == null) {
            _state.value = UpdateState.Failed(UpdateError.CHECKSUM, prNumber)
            return
        }

        val dir = File(app.cacheDir, "updates").apply { mkdirs() }
        val safeName = apk.name.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"), "_")
        val target = File(dir, safeName)
        val actual = try {
            download(apk.url, target, MAX_APK_BYTES)
        } catch (_: IOException) {
            target.delete()
            _state.value = UpdateState.Failed(UpdateError.DOWNLOAD, prNumber)
            return
        }
        _state.value = UpdateState.Verifying(label)
        if (!actual.equals(expected, ignoreCase = true)) {
            target.delete()
            _state.value = UpdateState.Failed(UpdateError.CHECKSUM, prNumber)
            return
        }
        if (!app.packageManager.canRequestPackageInstalls()) {
            val settings = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${app.packageName}"),
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { app.startActivity(settings) }
            _state.value = UpdateState.PermissionRequired(release, label, prNumber)
            return
        }
        try {
            val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", target)
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, APK_MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            app.startActivity(intent)
            _state.value = UpdateState.Ready(release, label)
        } catch (_: Exception) {
            _state.value = UpdateState.Failed(UpdateError.INSTALL, prNumber)
        }
    }

    private fun label(release: ReleaseInfo, prNumber: Int?): String =
        if (prNumber != null) "PR #$prNumber (0.0.0)" else release.versionName

    @Suppress("DEPRECATION")
    private fun installedVersion(): Pair<String, Long> {
        val info = app.packageManager.getPackageInfo(app.packageName, 0)
        return (info.versionName ?: "") to PackageInfoCompat.getLongVersionCode(info)
    }

    private fun readText(url: String, accept: String, maxBytes: Long): String =
        withConnection(url, accept) { connection ->
            val bytes = connection.inputStream.use { readLimited(it, maxBytes) }
            bytes.toString(Charsets.UTF_8)
        }

    private fun download(url: String, target: File, maxBytes: Long): String {
        val digest = MessageDigest.getInstance("SHA-256")
        var total = 0L
        withConnection(url, BINARY_ACCEPT) { connection ->
            connection.inputStream.use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (true) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        total += read
                        if (total > maxBytes) throw IOException("Download too large")
                        digest.update(buffer, 0, read)
                        output.write(buffer, 0, read)
                    }
                }
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it.toInt() and 0xff) }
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

    private fun <T> withConnection(url: String, accept: String, block: (HttpURLConnection) -> T): T {
        val connection = open(url, accept)
        try {
            return block(connection)
        } finally {
            connection.disconnect()
        }
    }

    private fun open(url: String, accept: String): HttpURLConnection {
        var current = URL(url)
        repeat(MAX_REDIRECTS + 1) { attempt ->
            val connection = (current.openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = 15_000
                readTimeout = 30_000
                setRequestProperty("User-Agent", "RadminVPN-for-Android")
                setRequestProperty("Accept", accept)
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
        const val TEXT_ACCEPT = "text/plain"
        const val BINARY_ACCEPT = "application/octet-stream"
        const val APK_MIME = "application/vnd.android.package-archive"
        const val MAX_REDIRECTS = 5
        const val MAX_JSON_BYTES = 2L * 1024 * 1024
        const val MAX_SUMS_BYTES = 1L * 1024 * 1024
        const val MAX_APK_BYTES = 200L * 1024 * 1024
    }
}
