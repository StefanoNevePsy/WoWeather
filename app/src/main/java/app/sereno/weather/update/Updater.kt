package app.sereno.weather.update

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import app.sereno.weather.data.net.Http
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import okhttp3.Request

/** One published version of the app. */
data class Release(val version: String, val notes: String, val url: String, val bytes: Long, val sha256: String?)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val release: Release) : UpdateState
    data class Downloading(val release: Release, val fraction: Float) : UpdateState
    data class Verifying(val release: Release) : UpdateState
    data class Ready(val release: Release) : UpdateState
    /** Android has not yet been told that Sereno may install packages. */
    data class NeedsPermission(val release: Release) : UpdateState
    data class Installing(val release: Release) : UpdateState
    data class Failed(val reason: Reason, val release: Release?) : UpdateState

    enum class Reason { Network, Corrupt, WrongSignature, Install }

    val pending: Release?
        get() = when (this) {
            is Available -> release
            is Downloading -> release
            is Verifying -> release
            is Ready -> release
            is NeedsPermission -> release
            is Installing -> release
            is Failed -> release
            else -> null
        }
}

/**
 * Keeps the app current from its own GitHub releases.
 *
 * A downloaded file is never trusted because of where it came from. Before
 * Android is asked to install it, it must match the digest GitHub publishes, be
 * this very app, be newer, and carry the same signing certificate as the copy
 * that is running. Android repeats the signature check itself.
 */
class Updater(private val context: Context, private val http: Http) {

    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state: StateFlow<UpdateState> = _state.asStateFlow()

    private val busy = Mutex()
    private val directory = File(context.cacheDir, "update")
    private val prefs = context.getSharedPreferences("sereno_updates", Context.MODE_PRIVATE)

    val installedVersion: String by lazy {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "0"
    }

    /** Asks GitHub for the latest release. Returns it when it is newer than this one. */
    suspend fun check(force: Boolean = false): Release? {
        val now = System.currentTimeMillis()
        if (!force && now - prefs.getLong(LAST_CHECK, 0) < CHECK_EVERY_MS) return _state.value.pending
        if (!busy.tryLock()) return _state.value.pending
        try {
            _state.value = UpdateState.Checking
            val release = withContext(Dispatchers.IO) { latest() }
            prefs.edit().putLong(LAST_CHECK, now).apply()
            val newer = release?.takeIf { Versions.isNewer(it.version, installedVersion) }
            _state.value = when {
                newer == null -> UpdateState.UpToDate
                file(newer).exists() -> UpdateState.Ready(newer)
                else -> UpdateState.Available(newer)
            }
            if (newer == null) directory.deleteRecursively()
            return newer
        } catch (e: CancellationException) {
            _state.value = UpdateState.Idle
            throw e
        } catch (_: Exception) {
            _state.value = UpdateState.Failed(UpdateState.Reason.Network, null)
            return null
        } finally {
            busy.unlock()
        }
    }

    /** Downloads and verifies. True when the file is ready to be installed. */
    suspend fun download(release: Release): Boolean {
        if (!busy.tryLock()) return false
        try {
            _state.value = UpdateState.Downloading(release, 0f)
            val target = file(release)
            if (!target.exists()) fetch(release, target)
            _state.value = UpdateState.Verifying(release)
            val problem = withContext(Dispatchers.IO) { problemWith(target, release) }
            if (problem != null) {
                target.delete()
                _state.value = UpdateState.Failed(problem, release)
                return false
            }
            _state.value = UpdateState.Ready(release)
            return true
        } catch (e: CancellationException) {
            _state.value = UpdateState.Available(release)
            throw e
        } catch (_: Exception) {
            _state.value = UpdateState.Failed(UpdateState.Reason.Network, release)
            return false
        } finally {
            busy.unlock()
        }
    }

    /** Hands the verified file to Android, which shows its own confirmation when it needs one. */
    suspend fun install(release: Release) = withContext(Dispatchers.IO) {
        if (!context.packageManager.canRequestPackageInstalls()) {
            _state.value = UpdateState.NeedsPermission(release)
            return@withContext
        }
        val apk = file(release)
        // Verified again: the file may have been waiting in the cache for days.
        val problem = if (apk.exists()) problemWith(apk, release) else UpdateState.Reason.Corrupt
        if (problem != null) {
            apk.delete()
            _state.value = UpdateState.Failed(problem, release)
            return@withContext
        }
        _state.value = UpdateState.Installing(release)
        runCatching {
            val installer = context.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
                setAppPackageName(context.packageName)
                setSize(apk.length())
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
                }
            }
            val id = installer.createSession(params)
            installer.openSession(id).use { session ->
                session.openWrite("sereno.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out) }
                    session.fsync(out)
                }
                // Mutable because the installer writes the outcome into it. The
                // intent is explicit, so it can only ever reach our receiver.
                val flags = PendingIntent.FLAG_UPDATE_CURRENT or
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
                val result = PendingIntent.getBroadcast(context, id, Intent(context, InstallReceiver::class.java), flags)
                session.commit(result.intentSender)
            }
        }.onFailure { _state.value = UpdateState.Failed(UpdateState.Reason.Install, release) }
        Unit
    }

    /**
     * True when Android will replace the app without asking: version 12 or later,
     * and this copy was itself installed by Sereno.
     */
    fun canInstallSilently(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || !context.packageManager.canRequestPackageInstalls()) return false
        return runCatching {
            context.packageManager.getInstallSourceInfo(context.packageName).installingPackageName == context.packageName
        }.getOrDefault(false)
    }

    fun onUnmeteredNetwork(): Boolean =
        context.getSystemService(ConnectivityManager::class.java)?.isActiveNetworkMetered == false

    fun dismiss() { _state.value = UpdateState.Idle }

    internal fun installFinished(success: Boolean, abortedByUser: Boolean) {
        val release = _state.value.pending
        _state.value = when {
            success -> UpdateState.UpToDate
            release == null -> UpdateState.Idle
            abortedByUser -> UpdateState.Ready(release)
            else -> UpdateState.Failed(UpdateState.Reason.Install, release)
        }
    }

    private fun file(release: Release) = File(directory, "sereno-${release.version}.apk")

    private fun latest(): Release? {
        val request = Request.Builder().url(LATEST)
            .header("Accept", "application/vnd.github+json").header("User-Agent", Http.USER_AGENT)
            .header("Cache-Control", "no-cache").build()
        http.client.newCall(request).execute().use { response ->
            if (response.code == 404) return null
            check(response.isSuccessful) { "HTTP ${response.code}" }
            return parse(http.json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject)
        }
    }

    private suspend fun fetch(release: Release, target: File) = withContext(Dispatchers.IO) {
        directory.deleteRecursively()
        directory.mkdirs()
        val partial = File(directory, "partial")
        // The shared client gives up after fifteen seconds in total, which is
        // right for a forecast and wrong for a download.
        val client = http.client.newBuilder().callTimeout(0, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).cache(null).build()
        client.newCall(Request.Builder().url(release.url).header("User-Agent", Http.USER_AGENT).build()).execute().use { response ->
            check(response.isSuccessful) { "HTTP ${response.code}" }
            val body = checkNotNull(response.body)
            val total = body.contentLength().takeIf { it > 0 } ?: release.bytes
            partial.outputStream().use { out ->
                val input = body.byteStream()
                val buffer = ByteArray(64 * 1024)
                var done = 0L
                var shown = -1
                while (true) {
                    ensureActive()
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    done += read
                    check(done <= MAX_BYTES) { "Too large" }
                    val percent = if (total > 0) (done * 100 / total).toInt() else 0
                    if (percent != shown) { shown = percent; _state.value = UpdateState.Downloading(release, percent / 100f) }
                }
                check(total <= 0 || done == total) { "Truncated" }
            }
        }
        check(partial.renameTo(target)) { "Rename failed" }
    }

    private fun problemWith(apk: File, release: Release): UpdateState.Reason? {
        if (release.sha256 != null && !sha256(apk).equals(release.sha256, ignoreCase = true)) return UpdateState.Reason.Corrupt
        val manager = context.packageManager
        val info = archiveInfo(manager, apk) ?: return UpdateState.Reason.Corrupt
        val mine = manager.getPackageInfo(context.packageName, signingFlag)
        if (info.packageName != context.packageName || versionCode(info) <= versionCode(mine)) return UpdateState.Reason.Corrupt
        val theirs = certificates(info)
        return if (theirs.isEmpty() || theirs != certificates(mine)) UpdateState.Reason.WrongSignature else null
    }

    @Suppress("DEPRECATION")
    private val signingFlag =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES or PackageManager.GET_SIGNATURES else PackageManager.GET_SIGNATURES

    private fun archiveInfo(manager: PackageManager, apk: File): PackageInfo? =
        manager.getPackageArchiveInfo(apk.absolutePath, signingFlag)

    @Suppress("DEPRECATION")
    private fun versionCode(info: PackageInfo): Long =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong()

    /** Some versions of Android leave `signingInfo` empty for a file that is not installed yet. */
    @Suppress("DEPRECATION")
    private fun certificates(info: PackageInfo): Set<String> {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.signingInfo?.apkContentsSigners ?: info.signatures else info.signatures
        return raw.orEmpty().map { it.toCharsString() }.toSet()
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) { val n = input.read(buffer); if (n < 0) break; digest.update(buffer, 0, n) }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    companion object {
        const val REPOSITORY = "StefanoNevePsy/WoWeather"
        private const val LATEST = "https://api.github.com/repos/$REPOSITORY/releases/latest"
        private const val DOWNLOADS = "https://github.com/$REPOSITORY/releases/download/"
        private const val LAST_CHECK = "last_check"
        private const val CHECK_EVERY_MS = 6 * 3600 * 1000L
        private const val MAX_BYTES = 150L * 1024 * 1024

        /** Reads GitHub's answer. Null when it holds no APK hosted on this repository. */
        internal fun parse(root: JsonObject): Release? {
            fun JsonObject.text(key: String) = this[key]?.jsonPrimitive?.contentOrNull
            if (root.text("draft") == "true" || root.text("prerelease") == "true") return null
            val tag = root.text("tag_name") ?: return null
            val asset = root["assets"]?.jsonArray?.map { it.jsonObject }?.firstOrNull {
                it.text("name")?.endsWith(".apk") == true && it.text("browser_download_url")?.startsWith(DOWNLOADS) == true
            } ?: return null
            // Used in a file name, so nothing but a version may pass.
            val version = tag.removePrefix("v").takeIf { Regex("[0-9]+(\\.[0-9]+)*").matches(it) } ?: return null
            return Release(
                version = version, notes = root.text("body").orEmpty().trim(), url = asset.text("browser_download_url")!!,
                bytes = asset["size"]?.jsonPrimitive?.longOrNull ?: 0,
                sha256 = asset.text("digest")?.takeIf { it.startsWith("sha256:") }?.removePrefix("sha256:"),
            )
        }
    }
}

object Versions {
    /** Compares part by part as numbers, so 2.10 is newer than 2.9. */
    fun isNewer(candidate: String, installed: String): Boolean {
        fun parts(v: String) = v.removePrefix("v").substringBefore('-').split('.').map { it.toIntOrNull() ?: 0 }
        val a = parts(candidate)
        val b = parts(installed)
        for (i in 0 until maxOf(a.size, b.size)) {
            val d = (a.getOrNull(i) ?: 0) - (b.getOrNull(i) ?: 0)
            if (d != 0) return d > 0
        }
        return false
    }
}
