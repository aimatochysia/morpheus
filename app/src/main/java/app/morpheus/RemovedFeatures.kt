package app.morpheus

import app.gamenative.ui.enums.AppOptionMenuType

/** Upstream features that needed GameNative's servers or paid plans, hidden in Morpheus. */
object RemovedFeatures {
    /** Other users' compatibility reports came from GameNative's server. */
    const val COMMUNITY_COMPATIBILITY = true

    val menuOptions = setOf(
        AppOptionMenuType.Optimize,
        AppOptionMenuType.AiDebugRun,
        AppOptionMenuType.GetSupport,
        AppOptionMenuType.SubmitFeedback,
        AppOptionMenuType.UseKnownConfig,
        AppOptionMenuType.BrowseCommunityConfigs,
    )
}
