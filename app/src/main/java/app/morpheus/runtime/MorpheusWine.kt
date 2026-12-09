package app.morpheus.runtime

import android.content.Context
import android.net.Uri
import app.gamenative.service.SteamService
import app.gamenative.utils.ManifestInstaller
import com.winlator.contents.ContentsManager
import kotlinx.coroutines.runBlocking
import timber.log.Timber
import java.io.File

/**
 * Morpheus's own Wine build (runtime/wine, Wine 11.3 arm64ec for bionic). It ships as a signed
 * content package in the runtime release and is installed through [ContentsManager], so a
 * container refers to it by its content entry name [IDENTIFIER].
 */
object MorpheusWine {
    /** Content entry name: "wine-" + versionName + "-" + versionCode of the package's profile.json. */
    const val IDENTIFIER = "wine-11.3-arm64ec-2"

    /** Earlier builds of the package that are replaced by [IDENTIFIER]. */
    @JvmField
    val REPLACED = setOf("wine-11.3-arm64ec-1")
    const val PACKAGE = "wine-11.3-arm64ec.wcp"

    @JvmStatic
    fun isInstalled(context: Context): Boolean {
        val manager = ContentsManager(context)
        manager.syncContents()
        return manager.getProfileByEntryName(IDENTIFIER) != null
    }

    /**
     * Downloads and installs the Wine package when [wineVersion] is Morpheus's Wine and it is
     * not installed yet. Blocks; call it off the main thread. Throws when it cannot install.
     */
    @JvmStatic
    @JvmOverloads
    fun ensureInstalledBlocking(context: Context, wineVersion: String?, onProgress: (Float) -> Unit = {}) {
        if (!IDENTIFIER.equals(wineVersion, ignoreCase = true) || isInstalled(context)) return
        val file = File(context.filesDir, "runtime/$PACKAGE")
        file.parentFile?.mkdirs()
        runBlocking {
            if (!(file.isFile && file.length() > 0)) {
                Timber.i("Downloading %s", PACKAGE)
                SteamService.fetchFileWithFallback(PACKAGE, file, context, onProgress)
            }
            val manager = ContentsManager(context)
            val (profile, reason, error) = ManifestInstaller.extractContent(manager, Uri.fromFile(file))
            checkNotNull(profile) { "Wine package could not be read: ${reason?.name ?: error?.message}" }
            check(ManifestInstaller.finishInstall(manager, profile)) { "Wine package could not be installed" }
        }
        file.delete()
        check(isInstalled(context)) { "$IDENTIFIER is not installed after installing $PACKAGE" }
        Timber.i("Installed %s", IDENTIFIER)
    }
}
