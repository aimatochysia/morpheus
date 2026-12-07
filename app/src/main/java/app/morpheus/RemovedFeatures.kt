package app.morpheus

import app.gamenative.ui.enums.AppOptionMenuType

/** Upstream features that needed GameNative's servers or paid plans, hidden in Morpheus. */
object RemovedFeatures {
    val menuOptions = setOf(
        AppOptionMenuType.Optimize,
        AppOptionMenuType.AiDebugRun,
        AppOptionMenuType.GetSupport,
        AppOptionMenuType.SubmitFeedback,
        AppOptionMenuType.UseKnownConfig,
        AppOptionMenuType.BrowseCommunityConfigs,
    )
}
