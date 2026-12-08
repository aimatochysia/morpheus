package app.morpheus.update

object ReleaseConfig {
    const val REPO = "aimatochysia/morpheus"
    const val LATEST_DOWNLOAD = "https://github.com/$REPO/releases/latest/download"
    fun releaseDownload(tag: String) = "https://github.com/$REPO/releases/download/$tag"

    /**
     * Runtime packs (Linux image, Wine/Proton, Box64, DXVK/VKD3D, GPU drivers, Windows components)
     * are files of this release, each with a `<file>.minisig` signature next to it. Bump the tag
     * when a pack changes in a way older app versions can't read. Release asset names can't hold
     * folders, so "dxwrapper/dxvk-2.7.1.tzst" is published as "dxwrapper--dxvk-2.7.1.tzst".
     */
    const val RUNTIME_TAG = "runtime-1"
    fun runtimeAssetName(fileName: String) = fileName.replace("/", "--")
    fun runtimeDownload(fileName: String) = "${releaseDownload(RUNTIME_TAG)}/${runtimeAssetName(fileName)}"

    /**
     * The project's minisign public key (key ID 5735785645FD09B1). Release manifests and
     * runtime packs must be signed by the matching secret key, which lives only in the
     * repository's Actions secrets.
     */
    const val MINISIGN_PUBLIC_KEY = "RWSxCf1FVng1V4x6VL50WDjw5NkThzDeIf1GM3Ey20PZgzAEyHo43Ueg"
}
