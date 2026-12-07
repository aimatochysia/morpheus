package app.gamenative.utils

import android.content.Context
import app.gamenative.BuildConfig
import app.morpheus.update.Minisign
import app.morpheus.update.ReleaseConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import java.util.concurrent.TimeUnit

@Serializable
data class UpdateInfo(
    val updateAvailable: Boolean,
    val versionCode: Int,
    val versionName: String,
    val downloadUrl: String,
    val releaseNotes: String? = null,
    /** Lowercase hex SHA-256 of the APK, from the signed manifest. */
    val sha256: String = "",
)

/** `update.json`, attached to every Morpheus release and signed with minisign. */
@Serializable
private data class ReleaseManifest(
    val versionCode: Int,
    val versionName: String,
    val tag: String,
    val apk: String,
    val sha256: String,
    val notes: String? = null,
)

/**
 * Checks the latest Morpheus release on GitHub. Nothing is offered unless `update.json`
 * carries a valid minisign signature from [ReleaseConfig.MINISIGN_PUBLIC_KEY].
 */
object UpdateChecker {
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    private fun fetch(url: String): ByteArray? {
        httpClient.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (!response.isSuccessful) {
                Timber.w("Update check: HTTP ${response.code} for $url")
                return null
            }
            return response.body?.bytes()
        }
    }

    @Suppress("UNUSED_PARAMETER")
    suspend fun checkForUpdate(context: Context): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val publicKey = Minisign.parsePublicKey(ReleaseConfig.MINISIGN_PUBLIC_KEY)
            if (publicKey == null) {
                Timber.i("Update check skipped: no release signing key built in")
                return@withContext null
            }
            val manifestBytes = fetch("${ReleaseConfig.LATEST_DOWNLOAD}/update.json") ?: return@withContext null
            val signature = fetch("${ReleaseConfig.LATEST_DOWNLOAD}/update.json.minisig") ?: return@withContext null
            if (!Minisign.verify(publicKey, manifestBytes, signature.toString(Charsets.UTF_8))) {
                Timber.e("Update check: update.json signature is invalid, ignoring the release")
                return@withContext null
            }
            val manifest = json.decodeFromString<ReleaseManifest>(manifestBytes.toString(Charsets.UTF_8))
            val sha = manifest.sha256.lowercase()
            if (!Regex("[0-9a-f]{64}").matches(sha) || manifest.apk.contains('/')) {
                Timber.e("Update check: malformed manifest")
                return@withContext null
            }
            UpdateInfo(
                updateAvailable = manifest.versionCode > BuildConfig.VERSION_CODE,
                versionCode = manifest.versionCode,
                versionName = manifest.versionName,
                downloadUrl = "${ReleaseConfig.releaseDownload(manifest.tag)}/${manifest.apk}",
                releaseNotes = manifest.notes,
                sha256 = sha,
            ).also { Timber.i("Update check: latest versionCode=${it.versionCode}, available=${it.updateAvailable}") }
        } catch (e: Exception) {
            Timber.e(e, "Error checking for updates")
            null
        }
    }
}
