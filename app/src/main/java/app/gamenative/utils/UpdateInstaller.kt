package app.gamenative.utils

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import app.gamenative.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File

object UpdateInstaller {
    private val httpClient = okhttp3.OkHttpClient.Builder()
        .connectTimeout(15, java.util.concurrent.TimeUnit.SECONDS)
        .readTimeout(60, java.util.concurrent.TimeUnit.SECONDS)
        .followRedirects(true)
        .build()

    /**
     * Downloads the release APK and installs it only if its SHA-256 matches [expectedSha256],
     * which came from the minisign-verified release manifest.
     */
    suspend fun downloadAndInstall(
        context: Context,
        downloadUrl: String,
        versionName: String,
        expectedSha256: String,
        onProgress: (Float) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            if (expectedSha256.isBlank()) {
                Timber.e("Update refused: no verified checksum")
                return@withContext false
            }
            val destFile = File(context.cacheDir, "morpheus-v$versionName.apk")
            Timber.i("Downloading update from $downloadUrl")

            val digest = java.security.MessageDigest.getInstance("SHA-256")
            httpClient.newCall(okhttp3.Request.Builder().url(downloadUrl).build()).execute().use { response ->
                if (!response.isSuccessful) {
                    Timber.e("Update download failed: HTTP ${response.code}")
                    return@withContext false
                }
                val body = response.body ?: return@withContext false
                val total = body.contentLength()
                var read = 0L
                body.byteStream().use { input ->
                    destFile.outputStream().use { output ->
                        val buffer = ByteArray(64 * 1024)
                        while (true) {
                            val n = input.read(buffer)
                            if (n < 0) break
                            output.write(buffer, 0, n)
                            digest.update(buffer, 0, n)
                            read += n
                            if (total > 0) onProgress(read.toFloat() / total)
                        }
                    }
                }
            }

            val actual = digest.digest().joinToString("") { "%02x".format(it) }
            if (!actual.equals(expectedSha256, ignoreCase = true)) {
                Timber.e("Update refused: checksum mismatch (expected $expectedSha256, got $actual)")
                destFile.delete()
                return@withContext false
            }

            Timber.i("Download verified: ${destFile.absolutePath}, ${destFile.length()} bytes")
            withContext(Dispatchers.Main) {
                installApk(context, destFile)
            }
            return@withContext true
        } catch (e: Exception) {
            Timber.e(e, "Error downloading/installing update")
            return@withContext false
        }
    }

    private fun installApk(context: Context, apkFile: File) {
        try {
            // Verify file exists before attempting installation
            if (!apkFile.exists()) {
                Timber.e("APK file does not exist: ${apkFile.absolutePath}")
                return
            }

            Timber.i("Installing APK from: ${apkFile.absolutePath}, size: ${apkFile.length()} bytes")

            val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                // Use FileProvider for Android 7.0+
                try {
                    FileProvider.getUriForFile(
                        context,
                        "${BuildConfig.APPLICATION_ID}.fileprovider",
                        apkFile
                    )
                } catch (e: Exception) {
                    Timber.e(e, "Error getting FileProvider URI")
                    return
                }
            } else {
                // Use file:// URI for older versions
                Uri.fromFile(apkFile)
            }

            Timber.i("FileProvider URI: $uri")
            Timber.i("File absolute path: ${apkFile.absolutePath}")
            Timber.i("File exists: ${apkFile.exists()}, size: ${apkFile.length()}")

            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, "application/vnd.android.package-archive")
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }

            // Grant URI permissions to the package installer
            val resInfoList = context.packageManager.queryIntentActivities(intent, 0)
            for (resolveInfo in resInfoList) {
                val packageName = resolveInfo.activityInfo.packageName
                context.grantUriPermission(
                    packageName,
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            }

            context.startActivity(intent)
            Timber.i("Install intent launched successfully")
        } catch (e: Exception) {
            Timber.e(e, "Error launching install intent")
        }
    }
}

