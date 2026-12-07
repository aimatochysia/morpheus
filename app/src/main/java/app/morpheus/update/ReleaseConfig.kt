package app.morpheus.update

object ReleaseConfig {
    const val REPO = "aimatochysia/morpheus"
    const val LATEST_DOWNLOAD = "https://github.com/$REPO/releases/latest/download"
    fun releaseDownload(tag: String) = "https://github.com/$REPO/releases/download/$tag"

    /**
     * Contents of the project's minisign `.pub` file. Empty until the release key exists;
     * while empty, the app never offers an update, because it could not verify one.
     */
    const val MINISIGN_PUBLIC_KEY = ""
}
