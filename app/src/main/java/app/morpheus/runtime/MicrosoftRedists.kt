package app.morpheus.runtime

import android.content.Context
import timber.log.Timber
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Visual C++ runtimes for games that don't ship their own installer. Morpheus never hosts
 * Microsoft files: the official redistributable installers are downloaded from Microsoft on the
 * device, cached, and handed to RedistInstallerExtractor, which takes only the DLLs it needs.
 */
object MicrosoftRedists {
    private const val CACHE_DIR = "redist-installers"
    private const val MAX_BYTES = 100L * 1024 * 1024

    /** Official Microsoft download links, x86 and x64 of the latest build of each family. */
    internal val URLS: Map<String, List<String>> = mapOf(
        "vcrun2005" to listOf(
            "https://download.microsoft.com/download/8/B/4/8B42259F-5D70-43F4-AC2E-4B208FD8D66A/vcredist_x86.EXE",
            "https://download.microsoft.com/download/8/B/4/8B42259F-5D70-43F4-AC2E-4B208FD8D66A/vcredist_x64.EXE",
        ),
        "vcrun2008" to listOf(
            "https://download.microsoft.com/download/5/D/8/5D8C65CB-C849-4025-8E95-C3966CAFD8AE/vcredist_x86.exe",
            "https://download.microsoft.com/download/5/D/8/5D8C65CB-C849-4025-8E95-C3966CAFD8AE/vcredist_x64.exe",
        ),
        "vcrun2010" to listOf(
            "https://download.microsoft.com/download/1/6/5/165255E7-1014-4D0A-B094-B6A430A6BFFC/vcredist_x86.exe",
            "https://download.microsoft.com/download/1/6/5/165255E7-1014-4D0A-B094-B6A430A6BFFC/vcredist_x64.exe",
        ),
        "vcrun2012" to listOf(
            "https://download.microsoft.com/download/1/6/B/16B06F60-3B20-4FF2-B699-5E9B7962F9AE/VSU_4/vcredist_x86.exe",
            "https://download.microsoft.com/download/1/6/B/16B06F60-3B20-4FF2-B699-5E9B7962F9AE/VSU_4/vcredist_x64.exe",
        ),
        "vcrun2013" to listOf(
            "https://aka.ms/highdpimfc2013x86enu",
            "https://aka.ms/highdpimfc2013x64enu",
        ),
        "vcrun2022" to listOf(
            "https://aka.ms/vs/17/release/vc_redist.x86.exe",
            "https://aka.ms/vs/17/release/vc_redist.x64.exe",
        ),
    )

    /**
     * Returns the cached installers for [identifier], downloading the missing ones. Blocking;
     * call off the main thread. Returns an empty list when offline or when a download fails.
     */
    fun installersFor(context: Context, identifier: String): List<File> {
        val urls = URLS[identifier] ?: return emptyList()
        val dirReady = File(context.filesDir, "$CACHE_DIR/$identifier")
        val haveAll = dirReady.listFiles()?.count { it.name.endsWith(".exe") && it.length() > 0 } == urls.size
        if (!haveAll && !app.gamenative.NetworkMonitor.hasInternet.value) return emptyList()
        val dir = File(context.filesDir, "$CACHE_DIR/$identifier").apply { mkdirs() }
        val files = urls.mapIndexed { i, _ -> File(dir, if (i == 0) "vcredist_x86.exe" else "vcredist_x64.exe") }
        for ((url, file) in urls.zip(files)) {
            if (file.isFile && file.length() > 0) continue
            if (!download(url, file)) return emptyList()
        }
        return files
    }

    private fun download(url: String, dest: File): Boolean {
        val part = File(dest.path + ".part")
        return try {
            var current = URL(url)
            var conn: HttpURLConnection
            var hops = 0
            while (true) {
                conn = (current.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15_000
                    readTimeout = 30_000
                    instanceFollowRedirects = false
                    setRequestProperty("User-Agent", "Morpheus")
                }
                val code = conn.responseCode
                if (code in 300..399 && hops < 8) {
                    val next = URL(current, conn.getHeaderField("Location") ?: break)
                    require(next.protocol == "https") { "Refusing non-HTTPS redirect" }
                    conn.disconnect()
                    current = next
                    hops++
                    continue
                }
                require(code == 200) { "HTTP $code for $current" }
                break
            }
            var total = 0L
            conn.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        total += n
                        require(total <= MAX_BYTES) { "Installer too large" }
                        out.write(buf, 0, n)
                    }
                }
            }
            conn.disconnect()
            part.renameTo(dest).also { Timber.i("Downloaded ${dest.name} ($total bytes) from $current") }
        } catch (e: Exception) {
            Timber.w(e, "Could not download $url")
            part.delete()
            false
        }
    }
}
