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
