package app.morpheus.runtime

import android.content.Context

/**
 * GameNative's legacy build bundled its runtime packs as APK assets. Morpheus ships none of
 * them, so every flavor downloads a pack unless the APK really contains it.
 */
object BundledAssets {
    fun has(context: Context, path: String): Boolean =
        runCatching { context.assets.open(path).close() }.isSuccess
}

/** Signed runtime packs, downloaded once into `files/runtime/` and kept there. */
object RuntimePacks {
    /**
     * Extracts [path] (for example "box86_64/box64-0.4.2-bionic.tzst") into [destination],
     * from the APK when bundled, otherwise from Morpheus's signed runtime release.
     */
    @JvmStatic
    fun extractTzst(context: Context, path: String, destination: java.io.File): Boolean {
        if (BundledAssets.has(context, path)) {
            return com.winlator.core.TarCompressorUtils.extract(
                com.winlator.core.TarCompressorUtils.Type.ZSTD, context.assets, path, destination,
            )
        }
        val file = ensure(context, path) ?: return false
        return com.winlator.core.TarCompressorUtils.extract(
            com.winlator.core.TarCompressorUtils.Type.ZSTD, file, destination,
        )
    }

    @JvmStatic
    fun ensure(context: Context, path: String): java.io.File? {
        val dest = java.io.File(context.filesDir, "runtime/$path")
        if (dest.isFile && dest.length() > 0) return dest
        dest.parentFile?.mkdirs()
        return runCatching {
            kotlinx.coroutines.runBlocking {
                app.gamenative.service.SteamService.fetchFileWithFallback(path, dest, context) {}
            }
            dest
        }.onFailure { timber.log.Timber.e(it, "Runtime pack $path unavailable") }.getOrNull()
    }
}
