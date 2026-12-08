package app.morpheus.update

object ReleaseConfig {
    const val REPO = "aimatochysia/morpheus"
    const val LATEST_DOWNLOAD = "https://github.com/$REPO/releases/latest/download"
    fun releaseDownload(tag: String) = "https://github.com/$REPO/releases/download/$tag"

    /**
     * The project's minisign public key (key ID 5735785645FD09B1). Release manifests and
     * runtime packs must be signed by the matching secret key, which lives only in the
     * repository's Actions secrets.
     */
    const val MINISIGN_PUBLIC_KEY = "RWSxCf1FVng1V4x6VL50WDjw5NkThzDeIf1GM3Ey20PZgzAEyHo43Ueg"
}
